package io.legado.app.ui.main.homepage

import io.legado.app.lib.theme.eInkGrayscale

import android.widget.Toast
import android.content.Intent
import android.net.Uri
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssSource
import io.legado.app.help.source.SourceHelp
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.GSON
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
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreHoriz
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import io.legado.app.ui.book.search.HotBookCard
import io.legado.app.ui.book.search.HotExtraCardView
import io.legado.app.ui.book.search.HotSourcesDialog
import io.legado.app.ui.main.discovery.DiscoverSourceType
import io.legado.app.ui.main.discovery.DiscoverViewModel
import io.legado.app.ui.main.discovery.SourceManageActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.main.homepage.HomepageQuickSourceStore
import io.legado.app.ui.main.homepage.HomepageWidgetStore
import io.legado.app.R
import io.legado.app.constant.PreferKey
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
import io.legado.app.ui.book.search.HotSourcesDialog
import io.legado.app.ui.book.search.SearchPill
import io.legado.app.ui.book.import.local.ImportBookActivity
import io.legado.app.ui.book.readRecord.ReadRecordActivity
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.main.homepage.modules.RankingModule
import io.legado.app.ui.main.homepage.modules.WaterfallItem
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.theme.pageCardElevatedContainerColor
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.theme.subtitleLarge
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.ui.widget.components.BookBottomSheet
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.http.okHttpClient
import okhttp3.Request
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage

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
 * 顶栏：我的头像 + 搜索框（点击进入独立搜索页）+ 导入 + 三点菜单（源管理/推荐设置/编辑首页组件/日志）。
 * 组件区按 HomepageWidgetStore 配置的顺序渲染：书架、快捷入口（选中的源卡片）、推荐（热门榜单）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    val scope = rememberCoroutineScope()
    var isNight by remember { mutableStateOf(AppConfig.isNightTheme) }
    var widgetConfigs by remember {
        mutableStateOf(HomepageWidgetStore.load(context))
    }
    var showEditDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showHotSettingsDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var openQuickSourceEditor by remember { mutableStateOf(false) }
    var importedNotice by remember { mutableStateOf<ImportedSourceNotice?>(null) }
    var importedNoticeVersion by remember { mutableStateOf(0) }
    var widgetRevision by remember { mutableStateOf(0) }
    LaunchedEffect(importedNoticeVersion) {
        if (importedNotice != null) {
            delay(3000)
            importedNotice = null
        }
    }
    val widgetContextColorScheme = MaterialTheme.colorScheme
    val widgetConfiguration = LocalConfiguration.current
    val widgetDensity = LocalDensity.current
    val quickSourceRevision = HomepageQuickSourceStore.revision
    val widgetShelfBooks = remember(uiState.shelfBooks) { uiState.shelfBooks.map { it.book } }
    val widgetRecentBooks = remember(uiState.recentBooks) { uiState.recentBooks.map { it.book } }
    val widgetQuickSources = remember(quickSourceRevision) { HomepageQuickSourceStore.load(context) }
    val widgetTheme = HomepageWidgetTheme(
        isNight = isNight,
        primary = widgetContextColorScheme.primary,
        onPrimary = widgetContextColorScheme.onPrimary,
        background = widgetContextColorScheme.background,
        surface = widgetContextColorScheme.surface,
        onSurface = widgetContextColorScheme.onSurface,
        onSurfaceVariant = widgetContextColorScheme.onSurfaceVariant,
        surfaceVariant = widgetContextColorScheme.surfaceVariant,
    )
    val widgetLayout = HomepageWidgetLayout(
        widthDp = widgetConfiguration.screenWidthDp,
        screenWidthDp = widgetConfiguration.screenWidthDp,
        fontScale = widgetDensity.fontScale,
        isLandscape = widgetConfiguration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE,
    )
    fun buildWidgetContextJson(widgetId: String, meta: HomepageWidgetMeta): String =
        HomepageWidgetContextBuilder.buildJson(
            widgetId = widgetId,
            meta = meta,
            shelfBooks = widgetShelfBooks,
            recentBooks = widgetRecentBooks,
            quickSources = widgetQuickSources,
            hotViewModel = hotViewModel,
            theme = widgetTheme,
            layout = widgetLayout,
        )

    val recommendColumns = 3
    Box(Modifier.fillMaxSize()) {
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
                // 伪搜索框：点击进入独立搜索页
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onOpenSearch() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.search),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                // 日间/夜间切换
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            isNight = !AppConfig.isNightTheme
                            AppConfig.isNightTheme = isNight
                            ThemeConfig.applyDayNight(context)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(if (isNight) R.drawable.ic_daytime else R.drawable.ic_moon),
                        contentDescription = if (isNight) "切换到日间" else "切换到夜间",
                        tint = topBarColors.contentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(onClick = { showImportDialog = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_import),
                        contentDescription = "导入",
                        tint = topBarColors.contentColor,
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
                            text = { Text("阅读记录") },
                            onClick = {
                                showMoreMenu = false
                                onOpenReadRecord()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("添加本地") },
                            onClick = {
                                showMoreMenu = false
                                context.startActivity<ImportBookActivity>()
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
                            text = { Text("添加快捷入口") },
                            onClick = {
                                showMoreMenu = false
                                openQuickSourceEditor = true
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
                val files = remember(widget.id, widgetRevision) {
                    HomepageWidgetStore.loadFiles(context, widget.id)
                }
                val style = remember(widget.id, widgetRevision) {
                    val parsed = HomepageWidgetStore.parseStyle(files.html)
                    HomepageWidgetStore.WidgetStyle(
                        title = parsed.title ?: files.meta.title,
                        columns = parsed.columns ?: files.meta.columns,
                    )
                }
                val contextJson = buildWidgetContextJson(widget.id, files.meta)
                HomepageWidgetSlot(
                    widgetId = widget.id,
                    files = files,
                    revision = widgetRevision,
                    contextJson = contextJson,
                    onOpenBook = { book ->
                        if (widget.id == "shelf") onShelfBookClick(book) else onBookClick(book)
                    },
                    onOpenSource = onOpenQuickSource,
                    onOpenShelf = onEnterShelf,
                    onOpenHistory = onOpenReadRecord,
                    onRefresh = { scope.launch { hotViewModel.refresh(true) } },
                    onToast = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
                    onError = { AppLog.put("HomepageWidget[${widget.id}] $it") },
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    when (widget.id) {
                        "shelf" -> HistoryAndShelfCard(
                            recentBooks = uiState.shelfBooks,
                            title = style.title?.takeUnless { it == "我的书架" } ?: "阅读记录",
                            onBookClick = onShelfBookClick,
                            onShelfClick = onEnterShelf,
                            onHistoryClick = onOpenReadRecord,
                            recommendColumns = recommendColumns,
                            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                        )

                        "quick" -> HomepageQuickEntries(
                            onOpenQuickSource = onOpenQuickSource,
                            columns = (style.columns ?: 5).coerceIn(1, 5),
                            title = style.title,
                            openEditor = openQuickSourceEditor,
                            onEditorOpened = { openQuickSourceEditor = false },
                            modifier = Modifier.padding(vertical = 8.dp),
                        )

                        "recommend" -> HomepageHotRecommendSection(
                            hotViewModel = hotViewModel,
                            onBookClick = onBookClick,
                            onSettings = { showHotSettingsDialog = true },
                            title = style.title ?: "推荐",
                            columns = 3,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
    importedNotice?.let { notice ->
        val label = notice.name.ifBlank { "新导入的源" }
        val message = if (notice.count > 1) {
            "已导入 ${notice.count} 个源，是否打开「$label」？"
        } else {
            "已导入「$label」，是否打开？"
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = with(LocalDensity.current) { bottomPaddingPx.toDp() } + 12.dp,
                )
                .fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { importedNotice = null }) {
                    Text("取消", color = pageSecondaryTextColor())
                }
                TextButton(
                    onClick = {
                        importedNotice = null
                        onOpenQuickSource(notice.type, notice.key)
                    },
                ) {
                    Text("打开")
                }
            }
        }
    }
    }

    if (showEditDialog) {
        HomepageWidgetEditDialog(
            configs = widgetConfigs,
            buildContextJson = { widget, meta -> buildWidgetContextJson(widget.id, meta) },
            onDismiss = { showEditDialog = false },
            onWidgetChanged = { widgetRevision++ },
            onConfirm = { updated ->
                widgetConfigs = updated
                HomepageWidgetStore.save(context, updated)
                showEditDialog = false
            },
        )
    }
    if (showImportDialog) {
        HomepageImportDialog(
            onDismiss = { showImportDialog = false },
            onImported = { type, key, name, count ->
                importedNotice = ImportedSourceNotice(type, key, name, count)
                importedNoticeVersion++
            },
        )
    }
    if (showHotSettingsDialog) {
        HotSourcesDialog(hotViewModel) { showHotSettingsDialog = false }
    }
    LaunchedEffect(showLogDialog) {
        if (showLogDialog) {
            (context as? AppCompatActivity)?.let { activity ->
                if (activity.supportFragmentManager.findFragmentByTag(
                        AppLogDialog::class.simpleName
                    ) == null
                ) {
                    activity.showDialogFragment<AppLogDialog>()
                }
            }
            showLogDialog = false
        }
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
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hotLoading = hotViewModel.loading
    if (hotViewModel.selections.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.subtitleLarge, fontWeight = FontWeight.Bold)
            HomepageLinkAction(text = "设置", onClick = onSettings)
        }
        val tabListState = rememberLazyListState()
        val activeIndex = hotViewModel.selections.indexOf(hotViewModel.activeSelection)
        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0) tabListState.animateScrollToItem(activeIndex)
        }
        LazyRow(
            state = tabListState,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(hotViewModel.selections) { selection ->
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
        val activeExtra = hotViewModel.activeSelection?.let {
            hotViewModel.isExtraSelection(it)
        } == true
        val extraList = if (activeExtra) hotViewModel.extraCards else emptyList()
        val bookList = if (activeExtra) emptyList() else hotViewModel.cards
        val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
        Box(
            Modifier.fillMaxWidth().pointerInput(hotViewModel.selections, hotViewModel.activeSelection) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onDragCancel = { totalDrag = 0f },
                    onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                    onDragEnd = {
                        val currentSelections = hotViewModel.selections
                        val index = currentSelections.indexOf(hotViewModel.activeSelection)
                        if (index >= 0) {
                            when {
                                totalDrag <= -swipeThreshold && index < currentSelections.lastIndex ->
                                    hotViewModel.selectAddress(currentSelections[index + 1])
                                totalDrag >= swipeThreshold && index > 0 ->
                                    hotViewModel.selectAddress(currentSelections[index - 1])
                            }
                        }
                    },
                )
            },
        ) {
            if (hotLoading && extraList.isEmpty() && bookList.isEmpty()) {
                Text(
                    "加载热门榜单…",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else if (activeExtra) {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    extraList.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { card ->
                                Box(Modifier.weight(1f)) {
                                    HotExtraCardView(
                                        card,
                                        onClick = {
                                            when (card.type) {
                                                "rss" -> ReadRssActivity.start(
                                                    context,
                                                    true,
                                                    card.sourceKey,
                                                    card.title,
                                                    card.url,
                                                )
                                                else -> context.startActivity<VideoPlayerActivity> {
                                                    putExtra("videoTitle", card.title)
                                                    putExtra("pyPluginId", card.sourceKey)
                                                    putExtra("pyVideoItemId", card.url)
                                                    putExtra(PreferKey.layoutModeOverride, 1)
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                            repeat(columns - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    bookList.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { card ->
                                Box(Modifier.weight(1f)) {
                                    HotBookCard(card, onClick = { onBookClick(card.book) })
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
}

/**
 * 快捷入口组件：用户从书源/订阅源/py源中勾选的源，以卡片显示，点击直接打开该源
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalGlideComposeApi::class)
@Composable
private fun HomepageQuickEntries(
    onOpenQuickSource: (type: String, key: String) -> Unit,
    columns: Int,
    title: String?,
    openEditor: Boolean = false,
    onEditorOpened: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val quickSourceRevision = HomepageQuickSourceStore.revision
    var quickSources by remember(quickSourceRevision) {
        mutableStateOf(HomepageQuickSourceStore.load(context))
    }
    var showSelectDialog by remember { mutableStateOf(false) }
    var showAllDialog by remember { mutableStateOf(false) }
    var imageTarget by remember { mutableStateOf<HomepageQuickSourceStore.QuickSource?>(null) }
    var linkTarget by remember { mutableStateOf<HomepageQuickSourceStore.QuickSource?>(null) }
    var linkInput by remember { mutableStateOf("") }
    var linkError by remember { mutableStateOf<String?>(null) }
    val iconScope = rememberCoroutineScope()

    fun applyIcon(target: HomepageQuickSourceStore.QuickSource, iconUri: String?) {
        val updated = HomepageQuickSourceStore.load(context).map {
            if (HomepageQuickSourceStore.identity(it) == HomepageQuickSourceStore.identity(target)) {
                it.copy(iconUri = iconUri)
            } else it
        }
        HomepageQuickSourceStore.save(context, updated)
        quickSources = updated
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val target = imageTarget ?: return@rememberLauncherForActivityResult
        imageTarget = null
        if (uri == null) return@rememberLauncherForActivityResult
        iconScope.launch(Dispatchers.IO) {
            val imported = HomepageQuickSourceStore.importIcon(context, uri, target.iconUri)
            withContext(Dispatchers.Main) {
                if (imported != null) {
                    applyIcon(target, imported)
                } else {
                    Toast.makeText(context, "图标导入失败，请换一张图片重试", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    LaunchedEffect(openEditor) {
        if (openEditor) {
            showSelectDialog = true
            onEditorOpened()
        }
    }
    val perRow = columns.coerceIn(1, 5)
    val hasOverflow = quickSources.size > perRow * 2
    val totalCells = if (hasOverflow) perRow * 2 else quickSources.size
    val rowCount = (totalCells + perRow - 1) / perRow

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
                for (rowIndex in 0 until rowCount) {
                    Row(Modifier.fillMaxWidth()) {
                        for (colIndex in 0 until perRow) {
                            val index = rowIndex * perRow + colIndex
                            when {
                                index >= totalCells -> Spacer(Modifier.weight(1f))
                                hasOverflow && index == totalCells - 1 -> QuickEntryCell(
                                    icon = Icons.Default.MoreHoriz,
                                    label = "更多",
                                    modifier = Modifier.weight(1f).clickable { showAllDialog = true },
                                )
                                else -> {
                                    val source = quickSources[index]
                                    QuickEntryCell(
                                        icon = when (source.type) {
                                            "rss" -> Icons.Default.RssFeed
                                            "py" -> Icons.Default.SwapHoriz
                                            else -> Icons.Default.ViewModule
                                        },
                                        label = source.name,
                                        imageUri = source.iconUri,
                                        modifier = Modifier.weight(1f).combinedClickable(
                                            onClick = { onOpenQuickSource(source.type, source.key) },
                                            onLongClick = { imageTarget = source },
                                        ),
                                    )
                                }
                            }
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
    if (showAllDialog) {
        AlertDialog(
            onDismissRequest = { showAllDialog = false },
            title = { Text("全部快捷入口") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().height(320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickSources.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { source ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.weight(1f).clickable {
                                        showAllDialog = false
                                        onOpenQuickSource(source.type, source.key)
                                    },
                                ) {
                                    Text(
                                        text = source.name,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (row.size < 2) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAllDialog = false }) { Text("关闭") }
            },
        )
    }
    imageTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { imageTarget = null },
            title = { Text("自定义图标") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = "为「${target.name}」设置图标",
                        style = MaterialTheme.typography.bodySmall,
                        color = pageSecondaryTextColor(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            imageTarget = null
                            imagePicker.launch(arrayOf("image/*"))
                        }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("  从本地选择图片", style = MaterialTheme.typography.bodyMedium)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            imageTarget = null
                            linkInput = target.iconUri
                                ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                                .orEmpty()
                            linkError = null
                            linkTarget = target
                        }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("  输入图片网络链接", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!target.iconUri.isNullOrBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                applyIcon(target, null)
                                imageTarget = null
                                Toast.makeText(context, "已恢复默认图标", Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text("  恢复默认图标", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { imageTarget = null }) { Text("取消") }
            },
        )
    }
    linkTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { linkTarget = null },
            title = { Text("图片网络链接") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = "为「${target.name}」设置网络图片地址",
                        style = MaterialTheme.typography.bodySmall,
                        color = pageSecondaryTextColor(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = {
                            linkInput = it
                            linkError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("图片链接") },
                        placeholder = { Text("https://example.com/icon.png") },
                    )
                    linkError?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val url = linkInput.trim()
                        if (!url.startsWith("http://", ignoreCase = true) &&
                            !url.startsWith("https://", ignoreCase = true)
                        ) {
                            linkError = "请输入以 http:// 或 https:// 开头的图片链接"
                        } else {
                            applyIcon(target, url)
                            linkTarget = null
                            linkError = null
                            Toast.makeText(context, "已设置网络图标", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { linkTarget = null }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun QuickEntryCell(
    icon: ImageVector,
    label: String,
    imageUri: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(pageAccentColor().copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            if (imageUri.isNullOrBlank()) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = pageAccentColor(),
                    modifier = Modifier.size(24.dp),
                )
            } else {
                GlideImage(
                    model = imageUri,
                    contentDescription = label,
                    modifier = Modifier.size(44.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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

    val pyGroups = remember(pySources) {
        HomeSourceManagementStore.groups("PY").assignments
    }
    fun groupsOf(raw: String?): List<String> =
        raw?.splitNotBlank(AppPattern.splitGroupRegex)?.toList().orEmpty()
    val allItems = remember(discoverSources, pySources, pyGroups) {
        buildList {
            discoverSources.filter { it.type == DiscoverSourceType.BOOK }.forEach {
                add(HomepageQuickSourceStore.QuickSource("book", it.key, it.name) to groupsOf(it.group))
            }
            discoverSources.filter { it.type == DiscoverSourceType.RSS }.forEach {
                add(HomepageQuickSourceStore.QuickSource("rss", it.key, it.name) to groupsOf(it.group))
            }
            pySources.forEach {
                add(HomepageQuickSourceStore.QuickSource("py", it.id, it.name) to
                    groupsOf(pyGroups["PY:${it.id}"]))
            }
        }
    }
    val tabs = listOf(
        "全部" to allItems,
        "书源" to allItems.filter { it.first.type == "book" },
        "订阅源" to allItems.filter { it.first.type == "rss" },
        "py源" to allItems.filter { it.first.type == "py" },
    )
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var selectedGroup by rememberSaveable { mutableStateOf("全部") }
    val selected = remember {
        mutableStateMapOf<String, HomepageQuickSourceStore.QuickSource>()
    }
    LaunchedEffect(Unit) {
        HomepageQuickSourceStore.load().forEach { selected[HomepageQuickSourceStore.identity(it)] = it }
    }
    var query by remember { mutableStateOf("") }
    val tabItems = tabs[selectedTab].second
    val groups = buildList {
        add("全部")
        tabItems.forEach { (_, sourceGroups) ->
            sourceGroups.forEach { if (it !in this) add(it) }
        }
    }
    val activeGroup = selectedGroup.takeIf { it in groups } ?: "全部"
    val currentItems = tabItems
        .filter { (source, sourceGroups) ->
            (activeGroup == "全部" || activeGroup in sourceGroups) &&
                source.name.contains(query, ignoreCase = true)
        }
        .map { it.first }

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
                        val selected = selectedTab == index
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            onClick = {
                                selectedTab = index
                                selectedGroup = "全部"
                            },
                        ) {
                            Text(
                                text = label,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    pageSecondaryTextColor()
                                },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    groups.forEach { group ->
                        val selected = activeGroup == group
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            onClick = { selectedGroup = group },
                        ) {
                            Text(
                                text = group,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    pageSecondaryTextColor()
                                },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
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
                                    val identity = HomepageQuickSourceStore.identity(source)
                                    if (identity in selected.keys) {
                                        selected.remove(identity)
                                    } else {
                                        selected[identity] = source
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = HomepageQuickSourceStore.identity(source) in selected.keys,
                                onCheckedChange = { checked ->
                                    val identity = HomepageQuickSourceStore.identity(source)
                                    if (checked) selected[identity] = source
                                    else selected.remove(identity)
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
    buildContextJson: (HomepageWidget, HomepageWidgetMeta) -> String,
    onDismiss: () -> Unit,
    onWidgetChanged: () -> Unit,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "勾选显示组件，长按拖动调整顺序",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = pageSecondaryTextColor(),
                    )
                    TextButton(
                        onClick = { showHomepageWidgetGuide(context) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text("说明文档") }
                }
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

    val editing = editingTemplateFor
    if (editing != null) {
        val files = remember(editing.id) { HomepageWidgetStore.loadFiles(context, editing.id) }
        val contextJson = remember(editing.id) { buildContextJson(editing, files.meta) }
        HomepageWidgetEditorDialog(
            widget = editing,
            contextJson = contextJson,
            onDismiss = { editingTemplateFor = null },
            onWidgetChanged = {
                onWidgetChanged()
                items.value = items.value.toList()
            },
        )
    }
}

/**
 * 首页导入弹窗：粘贴书源/订阅源内容或链接，自动识别类型并支持修改名称和分组
 */
@Composable
fun HomepageImportDialog(
    onDismiss: () -> Unit,
    onImported: (type: String, key: String, name: String, count: Int) -> Unit,
    initialText: String = "",
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember(initialText) { mutableStateOf(initialText) }
    var autoParsed by remember { mutableStateOf(false) }
    var drafts by remember { mutableStateOf<List<ImportSourceDraft>>(emptyList()) }
    var expandedGroupKey by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val bookGroups by appDb.bookSourceDao.flowEnabledGroups()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val rssGroups by appDb.rssSourceDao.flowGroups()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var nextKey by remember { mutableIntStateOf(0) }

    fun parseContent(content: String): List<ImportSourceDraft> {
        val text = content.trim().removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()
        val element = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyList()
        val objects = when (element) {
            is JsonArray -> element.filterIsInstance<JsonObject>()
            is JsonObject -> listOf(element)
            else -> emptyList()
        }
        return objects.mapNotNull { obj ->
            when {
                obj.has("bookSourceUrl") -> ImportSourceDraft(
                    key = nextKey++,
                    isBook = true,
                    json = obj.deepCopy(),
                    name = obj.stringField("bookSourceName"),
                    group = obj.stringField("bookSourceGroup"),
                )

                obj.has("sourceUrl") -> ImportSourceDraft(
                    key = nextKey++,
                    isBook = false,
                    json = obj.deepCopy(),
                    name = obj.stringField("sourceName"),
                    group = obj.stringField("sourceGroup"),
                )

                else -> null
            }
        }
    }

    fun parseInput(rawText: String = input) {
        if (loading) return
        val text = rawText.trim()
        if (text.isBlank()) {
            message = "请粘贴链接或源内容"
            return
        }
        scope.launch {
            loading = true
            message = null
            try {
                val direct = if (text.startsWith("{") || text.startsWith("[")) {
                    parseContent(text)
                } else {
                    emptyList()
                }
                val parsed = if (direct.isNotEmpty()) {
                    direct
                } else {
                    val urls = URL_REGEX.findAll(text)
                        .map { it.value.trimEnd(',', '，', ';', '；', '。', '.', ')', '）', ']', '】', '}', '》') }
                        .filter { it.startsWith("http://") || it.startsWith("https://") }
                        .distinct()
                        .toList()
                    if (urls.isEmpty()) {
                        parseContent(text)
                    } else {
                        val contents = withContext(Dispatchers.IO) {
                            urls.map { url ->
                                runCatching { fetchText(url) }.getOrNull()
                            }.filterNotNull()
                        }
                        if (contents.isEmpty()) error("链接内容获取失败")
                        contents.flatMap { parseContent(it) }
                    }
                }
                if (parsed.isEmpty()) {
                    message = "未识别到书源或订阅源"
                } else {
                    drafts = parsed
                    expandedGroupKey = null
                }
            } catch (e: Exception) {
                message = e.message ?: "解析失败"
            } finally {
                loading = false
            }
        }
    }

    val localFileLauncher = rememberLauncherForActivityResult(HandleFileContract()) { result ->
        val uris = result.uris.ifEmpty { listOfNotNull(result.uri) }
        if (uris.isEmpty() || loading) return@rememberLauncherForActivityResult
        scope.launch {
            loading = true
            message = null
            val fileContents = try {
                withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        context.contentResolver.openInputStream(uri)?.use {
                            it.readBytes().toString(Charsets.UTF_8)
                        }?.takeIf(String::isNotBlank)
                    }
                }
            } catch (e: Exception) {
                message = e.message ?: "读取本地文件失败"
                emptyList()
            } finally {
                loading = false
            }
            if (fileContents.isEmpty()) {
                if (message == null) message = "本地文件内容为空或无法读取"
                return@launch
            }
            val combined = fileContents.joinToString("\n")
            input = combined
            val parsed = fileContents.flatMap { parseContent(it) }
            if (parsed.isNotEmpty()) {
                drafts = parsed
                expandedGroupKey = null
            } else {
                parseInput(combined)
            }
        }
    }

    LaunchedEffect(initialText) {
        if (initialText.isNotBlank() && !autoParsed) {
            autoParsed = true
            parseInput(initialText)
        }
    }

    fun confirmImport() {
        if (drafts.isEmpty()) return
        val books = ArrayList<BookSource>()
        val rssSources = ArrayList<RssSource>()
        drafts.forEach { draft ->
            val obj = draft.json.deepCopy()
            val name = draft.name.trim()
            val group = draft.group.trim()
            if (draft.isBook) {
                obj.addProperty("bookSourceName", name)
                if (group.isNotEmpty()) obj.addProperty("bookSourceGroup", group)
                else obj.remove("bookSourceGroup")
                runCatching { GSON.fromJson(obj, BookSource::class.java) }
                    .getOrNull()?.let { books.add(it) }
            } else {
                obj.addProperty("sourceName", name)
                if (group.isNotEmpty()) obj.addProperty("sourceGroup", group)
                else obj.remove("sourceGroup")
                runCatching { GSON.fromJson(obj, RssSource::class.java) }
                    .getOrNull()?.let { rssSources.add(it) }
            }
        }
        val total = books.size + rssSources.size
        if (total == 0) {
            message = "导入失败：内容格式不正确"
            return
        }
        if (books.isNotEmpty()) SourceHelp.insertBookSource(*books.toTypedArray())
        if (rssSources.isNotEmpty()) SourceHelp.insertRssSource(*rssSources.toTypedArray())
        val firstBook = books.firstOrNull()
        val firstRss = rssSources.firstOrNull()
        when {
            firstBook != null -> onImported(
                "book",
                "BOOK:${firstBook.bookSourceUrl}",
                firstBook.bookSourceName,
                total,
            )
            firstRss != null -> onImported(
                "rss",
                "RSS:${firstRss.sourceUrl}",
                firstRss.sourceName,
                total,
            )
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text(if (drafts.isEmpty()) "导入" else "确认导入") },
        text = {
            Column(
                modifier = if (drafts.isEmpty()) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                },
            ) {
                if (drafts.isEmpty()) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        label = { Text("粘贴链接或书源/订阅源内容") },
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            localFileLauncher.launch {
                                mode = HandleFileContract.FILE
                                allowExtensions = arrayOf("json", "txt")
                                multiple = true
                            }
                        },
                        enabled = !loading,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_import),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("  本地导入", modifier = Modifier.padding(start = 4.dp))
                    }
                    Text(
                        text = "支持 .json / .txt 书源或订阅源，可多选",
                        style = MaterialTheme.typography.labelSmall,
                        color = pageSecondaryTextColor(),
                    )
                } else {
                    Text(
                        text = "识别到 ${drafts.size} 个源，可修改名称和分组",
                        style = MaterialTheme.typography.bodySmall,
                        color = pageSecondaryTextColor(),
                    )
                    drafts.forEachIndexed { index, draft ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(
                                    text = if (draft.isBook) "书源 ${index + 1}" else "订阅源 ${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                OutlinedTextField(
                                    value = draft.name,
                                    onValueChange = { value ->
                                        drafts = drafts.map {
                                            if (it.key == draft.key) it.copy(name = value) else it
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    singleLine = true,
                                    label = { Text("名称") },
                                )
                                Box {
                                    OutlinedTextField(
                                        value = draft.group,
                                        onValueChange = { value ->
                                            drafts = drafts.map {
                                                if (it.key == draft.key) it.copy(group = value) else it
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        singleLine = true,
                                        label = { Text("分组") },
                                        trailingIcon = {
                                            IconButton(onClick = { expandedGroupKey = draft.key }) {
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = "选择分组")
                                            }
                                        },
                                    )
                                    DropdownMenu(
                                        expanded = expandedGroupKey == draft.key,
                                        onDismissRequest = { expandedGroupKey = null },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("未分组") },
                                            onClick = {
                                                drafts = drafts.map {
                                                    if (it.key == draft.key) it.copy(group = "") else it
                                                }
                                                expandedGroupKey = null
                                            },
                                        )
                                        val groups = if (draft.isBook) bookGroups else rssGroups
                                        groups.forEach { group ->
                                            DropdownMenuItem(
                                                text = { Text(group) },
                                                onClick = {
                                                    drafts = drafts.map {
                                                        if (it.key == draft.key) it.copy(group = group) else it
                                                    }
                                                    expandedGroupKey = null
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("  解析中…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (drafts.isEmpty()) {
                TextButton(onClick = { parseInput() }, enabled = !loading) { Text("解析") }
            } else {
                TextButton(onClick = { confirmImport() }, enabled = !loading) { Text("导入") }
            }
        },
        dismissButton = {
            if (drafts.isEmpty()) {
                TextButton(onClick = onDismiss, enabled = !loading) { Text("取消") }
            } else {
                TextButton(
                    onClick = {
                        drafts = emptyList()
                        message = null
                    },
                    enabled = !loading,
                ) { Text("返回") }
            }
        },
    )
}

private data class ImportSourceDraft(
    val key: Int,
    val isBook: Boolean,
    val json: JsonObject,
    val name: String,
    val group: String,
)

private data class ImportedSourceNotice(
    val type: String,
    val key: String,
    val name: String,
    val count: Int,
)

private val URL_REGEX = Regex("""https?://[^\s"'<>]+""")

private fun JsonObject.stringField(name: String): String {
    val value = get(name) ?: return ""
    return if (value.isJsonPrimitive) value.asString else ""
}

private suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
    okHttpClient.newCall(
        Request.Builder().url(url).build(),
    ).execute().use { resp ->
        require(resp.isSuccessful) { "HTTP ${resp.code}" }
        resp.body?.string().orEmpty()
    }
}

