package io.legado.app.ui.main.homepage

import io.legado.app.ui.widget.icons.AppIcons

import io.legado.app.lib.theme.eInkGrayscale

import android.widget.Toast
import android.content.Intent
import android.net.Uri
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssSource
import io.legado.app.help.python.PyLoader
import io.legado.app.help.source.SourceHelp
import io.legado.app.ui.association.ImportedSourcePromptBanner
import io.legado.app.ui.association.ImportedSourcePromptStore
import io.legado.app.utils.GSON
import io.legado.app.utils.SourceLinkExtractor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import io.legado.app.ui.book.search.HotSourcesSettingsActivity
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.main.discovery.SourceManageActivity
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
import io.legado.app.ui.book.search.SearchPill
import io.legado.app.ui.book.import.local.ImportBookActivity
import io.legado.app.ui.book.readRecord.ReadRecordActivity
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.main.homepage.modules.RankingModule
import io.legado.app.ui.main.homepage.modules.WaterfallItem
import io.legado.app.ui.theme.pageAccentColor
import io.legado.app.ui.theme.pageCardElevatedContainerColor
import io.legado.app.ui.theme.pageContentBackgroundColor
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.theme.subtitleLarge
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.ui.widget.compose.TopBarCustomIcons
import io.legado.app.ui.widget.compose.TopBarIcon
import io.legado.app.ui.widget.compose.TopBarIconEditorActivity
import io.legado.app.ui.widget.compose.TopBarIconKind
import io.legado.app.ui.widget.compose.TopBarIconScope
import io.legado.app.ui.widget.components.dialog.AppAdaptiveDialog
import io.legado.app.ui.widget.components.BookBottomSheet
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.config.TopBarConfig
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
    onLocalImportRequested: () -> Unit = {},
    localImportNotice: ImportedSourceNotice? = null,
    onLocalImportNoticeConsumed: () -> Unit = {},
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

    var activeBackWidgetId by remember { mutableStateOf<String?>(null) }
    val backConsumers = remember { mutableMapOf<String, () -> Boolean>() }
    LaunchedEffect(showSearchPage) {
        if (showSearchPage) activeBackWidgetId = null
    }
    BackHandler(
        enabled = activeBackWidgetId != null &&
            !showSearchPage && !showManageSheet && !showBookSheet,
    ) {
        val id = activeBackWidgetId ?: return@BackHandler
        val consumed = backConsumers[id]?.invoke() == true
        activeBackWidgetId = null
        if (!consumed) {
            backConsumers.remove(id)
        }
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
            onShelfBookLongClick = { book ->
                onBookClick(book.name, book.author, book.bookUrl, book.origin, book.coverUrl)
            },
            onEnterShelf = { context.startActivity<BookshelfActivity>() },
            onOpenReadRecord = { context.startActivity<ReadRecordActivity>() },
            onOpenQuickSource = onOpenQuickSource,
            onLocalImportRequested = onLocalImportRequested,
            localImportNotice = localImportNotice,
            onLocalImportNoticeConsumed = onLocalImportNoticeConsumed,
            onWidgetBackInterceptorChange = { widgetId, enabled ->
                if (enabled) {
                    activeBackWidgetId = widgetId
                } else if (activeBackWidgetId == widgetId) {
                    activeBackWidgetId = null
                }
            },
            onRegisterWidgetBackConsumer = { widgetId, consumer ->
                backConsumers[widgetId] = consumer
            },
            onUnregisterWidgetBackConsumer = { widgetId ->
                backConsumers.remove(widgetId)
            },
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
 * 顶栏：源管理 + 搜索框（点击进入独立搜索页）+ 导入 + 三点菜单（添加本地/阅读记录/添加快捷入口/添加推荐分类/编辑首页组件/日志）。
 * 组件区按 HomepageWidgetStore 配置的顺序渲染：我的书架、快捷入口（选中的源卡片）、推荐榜单（热门榜单）。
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
    onShelfBookLongClick: (SearchBook) -> Unit,
    onEnterShelf: () -> Unit,
    onOpenReadRecord: () -> Unit,
    onOpenQuickSource: (type: String, key: String) -> Unit,
    onLocalImportRequested: () -> Unit,
    localImportNotice: ImportedSourceNotice? = null,
    onLocalImportNoticeConsumed: () -> Unit = {},
    onWidgetBackInterceptorChange: (String, Boolean) -> Unit,
    onRegisterWidgetBackConsumer: (String, () -> Boolean) -> Unit,
    onUnregisterWidgetBackConsumer: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isNight by remember { mutableStateOf(AppConfig.isNightTheme) }
    var widgetConfigs by remember {
        mutableStateOf(HomepageWidgetStore.load(context))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        widgetConfigs = HomepageWidgetStore.load(context)
    }
    var showImportDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var openQuickSourceEditor by remember { mutableStateOf(false) }
    val widgetRevision = HomepageWidgetStore.revision
    LaunchedEffect(localImportNotice) {
        val notice = localImportNotice ?: return@LaunchedEffect
        ImportedSourcePromptStore.show(notice.type, notice.key, notice.name, notice.count)
        onLocalImportNoticeConsumed()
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
            resourceUrl = HomepageWidgetResourceRegistry::toProxyUrl,
        )

    val recommendColumns = 3
    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageContentBackgroundColor()),
    ) {
        // ---- 顶栏：源管理 + 搜索框 + 三点菜单 ----
        val topBarColors = pageTopBarColors()
        val actionContainerSize = maxOf(TopBarConfig.actionContainerSize(context), TopBarCustomIcons.iconSize + 8f).dp
        val actionIconSize = TopBarCustomIcons.iconSize.dp
        Box(
            modifier = Modifier
                .pageTopBarBackground(topBarColors)
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { context.startActivity<SourceManageActivity>() },
                    modifier = Modifier.size(actionContainerSize),
                ) {
                    TopBarIcon(
                        kind = TopBarIconKind.SOURCE_MANAGE,
                        contentDescription = "源管理",
                        tint = topBarColors.contentColor,
                        modifier = Modifier.size(actionIconSize),
                    )
                }
                // 伪搜索框：点击进入独立搜索页
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp, top = 8.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onOpenSearch() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TopBarIcon(
                        kind = TopBarIconKind.SEARCH,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(actionIconSize),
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
                        .size(actionContainerSize)
                        .clickable {
                            isNight = !AppConfig.isNightTheme
                            AppConfig.isNightTheme = isNight
                            ThemeConfig.applyDayNight(context)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    TopBarIcon(
                        kind = if (isNight) TopBarIconKind.THEME_DAY else TopBarIconKind.THEME_NIGHT,
                        contentDescription = if (isNight) "切换到日间" else "切换到夜间",
                        tint = topBarColors.contentColor,
                        modifier = Modifier.size(actionIconSize),
                        scope = TopBarIconScope.HOME,
                        specOverride = TopBarCustomIcons.spec(
                            TopBarIconScope.HOME,
                            if (isNight) "theme_day" else "theme_night",
                        ),
                    )
                }
                IconButton(
                    onClick = { showImportDialog = true },
                    modifier = Modifier.size(actionContainerSize),
                ) {
                    TopBarIcon(
                        kind = TopBarIconKind.IMPORT,
                        contentDescription = "导入",
                        tint = topBarColors.contentColor,
                        modifier = Modifier.size(actionIconSize),
                    )
                }
                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.size(actionContainerSize),
                    ) {
                        TopBarIcon(
                            kind = TopBarIconKind.MORE,
                            contentDescription = "更多",
                            tint = topBarColors.contentColor,
                            modifier = Modifier.size(actionIconSize),
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("添加本地") },
                            onClick = {
                                showMoreMenu = false
                                context.startActivity<ImportBookActivity>()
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
                            text = { Text("添加快捷入口") },
                            onClick = {
                                showMoreMenu = false
                                openQuickSourceEditor = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("添加推荐分类") },
                            onClick = {
                                showMoreMenu = false
                                context.startActivity<HotSourcesSettingsActivity>()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("编辑首页组件") },
                            onClick = {
                                showMoreMenu = false
                                HomepageWidgetEditorActivity.start(context)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("日志") },
                            onClick = {
                                showMoreMenu = false
                                showLogDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("图标管理") },
                            onClick = {
                                showMoreMenu = false
                                TopBarIconEditorActivity.start(context, TopBarIconEditorActivity.GROUP_HOME)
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
                    onBackInterceptorChange = { enabled ->
                        onWidgetBackInterceptorChange(widget.id, enabled)
                    },
                    onRegisterBackConsumer = { consumer ->
                        onRegisterWidgetBackConsumer(widget.id, consumer)
                    },
                    onUnregisterBackConsumer = {
                        onUnregisterWidgetBackConsumer(widget.id)
                    },
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    when (widget.id) {
                        "shelf" -> HistoryAndShelfCard(
                            recentBooks = uiState.shelfBooks,
                            title = style.title ?: "我的书架",
                            onBookClick = onShelfBookClick,
                            onBookLongClick = onShelfBookLongClick,
                            onShelfClick = onEnterShelf,
                            onTitleLongClick = { HomepageWidgetEditorActivity.start(context, "shelf") },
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
                            onBookLongClick = { book -> SearchActivity.start(context, book.name) },
                            onSettings = { context.startActivity<HotSourcesSettingsActivity>() },
                            onWidgetsEdit = { HomepageWidgetEditorActivity.start(context, "recommend") },
                            title = style.title ?: "推荐榜单",
                            columns = 3,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth(),
    ) {
        ImportedSourcePromptBanner(
            notice = ImportedSourcePromptStore.notice,
            bottomPaddingPx = bottomPaddingPx,
            onCancel = { ImportedSourcePromptStore.dismiss() },
            onOpen = { type, key ->
                ImportedSourcePromptStore.dismiss()
                onOpenQuickSource(type, key)
            },
        )
    }
    }

    if (showImportDialog) {
        HomepageImportDialog(
            onDismiss = { showImportDialog = false },
            onImported = { type, key, name, count ->
                ImportedSourcePromptStore.show(type, key, name, count)
            },
            onLocalImportRequested = onLocalImportRequested,
        )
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
    onBookLongClick: (SearchBook) -> Unit,
    onSettings: () -> Unit,
    onWidgetsEdit: () -> Unit,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.subtitleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onSettings() },
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clickable { onSettings() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.Add,
                        contentDescription = "选择推荐分类",
                        tint = pageSecondaryTextColor(),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            HomepageLinkAction(text = "组件", onClick = onWidgetsEdit)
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
                                    HotBookCard(
                                        card,
                                        onClick = { onBookClick(card.book) },
                                        onCoverLongClick = { onBookLongClick(card.book) },
                                        compactTitle = true,
                                        authorColor = pageSecondaryTextColor(),
                                    )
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
        val target = imageTarget
        imageTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        iconScope.launch(Dispatchers.IO) {
            val imported = HomepageQuickSourceStore.importIcon(context, uri, target.iconUri)
            withContext(Dispatchers.Main) {
                if (imported != null) {
                    applyIcon(target, imported)
                    Toast.makeText(context, "已设置自定义图标", Toast.LENGTH_SHORT).show()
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
    val hasOverflow = quickSources.size >= 9
    val showAddCell = quickSources.size in 1..8
    val totalCells = if (hasOverflow) perRow * 2 else quickSources.size + if (showAddCell) 1 else 0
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
                                    icon = AppIcons.MoreHoriz,
                                    label = "更多",
                                    modifier = Modifier.weight(1f).clickable { showAllDialog = true },
                                )
                                showAddCell && index == quickSources.size -> QuickEntryCell(
                                    icon = AppIcons.Add,
                                    label = "添加",
                                    modifier = Modifier.weight(1f).clickable { showSelectDialog = true },
                                )
                                index >= quickSources.size -> Spacer(Modifier.weight(1f))
                                else -> {
                                    val source = quickSources[index]
                                    QuickEntryCell(
                                        icon = when (source.type) {
                                            "rss" -> AppIcons.RssFeed
                                            "py" -> AppIcons.SwapHoriz
                                            else -> AppIcons.ViewModule
                                        },
                                        label = source.name,
                                        imageUri = source.iconUri,
                                        modifier = Modifier.weight(1f).combinedClickable(
                                            onClick = { onOpenQuickSource(source.type, source.key) },
                                            onLongClick = {
                                                linkInput = source.iconUri
                                                    ?.takeIf {
                                                        it.startsWith("http://", ignoreCase = true) ||
                                                            it.startsWith("https://", ignoreCase = true)
                                                    }
                                                    .orEmpty()
                                                linkError = null
                                                imageTarget = source
                                            },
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
            onSaved = { selected ->
                quickSources = selected
                HomepageQuickSourceStore.save(context, selected)
            },
            onDismiss = {
                showSelectDialog = false
            },
        )
    }
    if (showAllDialog) {
        AlertDialog(
            onDismissRequest = { showAllDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("全部快捷入口")
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            showAllDialog = false
                            showSelectDialog = true
                        },
                    ) { Text("添加") }
                }
            },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = "长按下方入口可移除；首页长按入口图标可设置自定义图标。",
                        style = MaterialTheme.typography.bodySmall,
                        color = pageSecondaryTextColor(),
                    )
                    Spacer(Modifier.height(8.dp))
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
                                        modifier = Modifier.weight(1f).combinedClickable(
                                            onClick = {
                                                showAllDialog = false
                                                onOpenQuickSource(source.type, source.key)
                                            },
                                            onLongClick = {
                                                val updated = HomepageQuickSourceStore.load(context)
                                                    .filterNot {
                                                        HomepageQuickSourceStore.identity(it) ==
                                                            HomepageQuickSourceStore.identity(source)
                                                    }
                                                HomepageQuickSourceStore.save(context, updated)
                                                quickSources = updated
                                                Toast.makeText(context, "已清除「${source.name}」", Toast.LENGTH_SHORT).show()
                                            },
                                        ),
                                    ) {
                                        Text(
                                            text = source.name,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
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
                            imagePicker.launch(arrayOf("image/*"))
                        }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("  从本地选择图片", style = MaterialTheme.typography.bodyMedium)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "输入图片网络链接",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                    )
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
                    if (!target.iconUri.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                applyIcon(target, null)
                                imageTarget = null
                                Toast.makeText(context, "已恢复默认图标", Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(AppIcons.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text("  恢复默认图标", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val url = linkInput.trim()
                        if (url.isEmpty()) {
                            imageTarget = null
                            linkError = null
                        } else if (!url.startsWith("http://", ignoreCase = true) &&
                            !url.startsWith("https://", ignoreCase = true)
                        ) {
                            linkError = "请输入以 http:// 或 https:// 开头的图片链接"
                        } else {
                            applyIcon(target, url)
                            imageTarget = null
                            linkError = null
                            Toast.makeText(context, "已设置网络图标", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { imageTarget = null }) { Text("取消") }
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
 * 首页导入弹窗：粘贴书源/订阅源内容或链接，自动识别类型并支持修改名称和分组
 */
@Composable
fun HomepageImportDialog(
    onDismiss: () -> Unit,
    onImported: (type: String, key: String, name: String, count: Int) -> Unit,
    onLocalImportRequested: () -> Unit = {},
    initialText: String = "",
    initialContents: List<String> = emptyList(),
    initialPyDrafts: List<ImportSourceDraft> = emptyList(),
    confirmOnly: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember(initialText) { mutableStateOf(initialText) }
    var autoParsed by remember { mutableStateOf(false) }
    val initialDrafts = remember(initialContents, initialPyDrafts) {
        var key = 0
        initialContents.flatMap { parseImportContent(it) { key++ } } +
            initialPyDrafts.map { it.copy(key = key++) }
    }
    var drafts by remember { mutableStateOf<List<ImportSourceDraft>>(initialDrafts) }
    var expandedGroupKey by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val bookGroups by appDb.bookSourceDao.flowEnabledGroups()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val rssGroups by appDb.rssSourceDao.flowGroups()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var nextKey by remember { mutableIntStateOf(initialDrafts.size) }
    var existingKeys by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var checkedKeys by remember { mutableStateOf<Set<Int>>(emptySet()) }

    // 检测草稿中哪些源已存在：新增默认勾选，已有源需手动勾选才覆盖导入
    // 仅按源标识重算，避免编辑名称/分组时重置用户已勾选的覆盖项
    val draftSignature = remember(drafts) {
        drafts.joinToString("|") { "${it.key}:${it.isPy}:${it.pluginId}:${it.json}" }
    }
    LaunchedEffect(draftSignature) {
        if (drafts.isEmpty()) {
            existingKeys = emptySet()
            checkedKeys = emptySet()
            return@LaunchedEffect
        }
        val existing = withContext(Dispatchers.IO) {
            drafts.associate { draft ->
                val exists = when {
                    draft.isPy -> runCatching {
                        PyLoader.getMeta(draft.pluginId.ifBlank { "plugin" }) != null
                    }.getOrDefault(false)
                    draft.isBook -> {
                        val url = draft.json.stringField("bookSourceUrl")
                        url.isNotBlank() && appDb.bookSourceDao.getBookSource(url) != null
                    }
                    else -> {
                        val url = draft.json.stringField("sourceUrl")
                        url.isNotBlank() && appDb.rssSourceDao.getByKey(url) != null
                    }
                }
                draft.key to exists
            }
        }
        existingKeys = existing.filterValues { it }.keys.toSet()
        checkedKeys = drafts.filterNot { existing[it.key] == true }.map { it.key }.toSet()
    }

    fun parseContent(content: String): List<ImportSourceDraft> =
        parseImportContent(content) { nextKey++ }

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
                // 多链接并行抓取，单个链接超时 6 秒，整体上限随链接数放宽（最多 20 秒）
                val linkCount = SourceLinkExtractor.extract(text).size.coerceAtLeast(1)
                val parsed = withTimeout((4000L + 4000L * linkCount).coerceAtMost(20000L)) {
                    val direct = if (text.startsWith("{") || text.startsWith("[") || isPySourceText(text)) {
                        parseContent(text)
                    } else {
                        emptyList()
                    }
                    if (direct.isNotEmpty()) {
                        direct
                    } else {
                        val sourceUrls = runCatching {
                            com.jayway.jsonpath.JsonPath.parse(text)
                                .read<List<String>>("$.sourceUrls")
                        }.getOrNull()
                        // 文本本身不是源时：先取 JSON 里的 sourceUrls，否则用增强的链接提取器
                        val urls = if (!sourceUrls.isNullOrEmpty()) {
                            sourceUrls.mapNotNull { SourceLinkExtractor.extract(it).firstOrNull() }
                        } else {
                            SourceLinkExtractor.extractSorted(text)
                        }
                        if (urls.isEmpty()) {
                            parseContent(text)
                        } else {
                            val contents = fetchSourceContents(urls)
                            if (contents.isEmpty()) error("链接内容获取失败")
                            contents.flatMap { parseContent(it) }
                        }
                    }
                }
                if (parsed.isEmpty()) {
                    message = "未识别到书源、订阅源或 py 源"
                } else {
                    drafts = parsed
                    expandedGroupKey = null
                }
            } catch (e: TimeoutCancellationException) {
                drafts = emptyList()
                message = "解析失败"
            } catch (e: Exception) {
                message = e.message ?: "解析失败"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(initialText) {
        if (!confirmOnly && initialContents.isEmpty() && initialText.isNotBlank() && !autoParsed) {
            autoParsed = true
            parseInput(initialText)
        }
    }

    fun confirmImport() {
        val checkedDrafts = drafts.filter { it.key in checkedKeys }
        if (checkedDrafts.isEmpty()) {
            message = if (drafts.isEmpty()) "未识别到可导入的源" else "请至少勾选一个源"
            return
        }
        val books = ArrayList<BookSource>()
        val rssSources = ArrayList<RssSource>()
        val pyPlugins = ArrayList<Triple<String, String, String>>()
        checkedDrafts.forEach { draft ->
            val name = draft.name.trim()
            val group = draft.group.trim()
            when {
                draft.isPy -> {
                    val pluginId = draft.pluginId.ifBlank { "plugin" }
                    val localMeta = runCatching { PyLoader.getMeta(pluginId) }.getOrNull()
                    val meta = (localMeta ?: PyLoader.PyPluginMeta(id = pluginId)).copy(
                        id = pluginId,
                        name = name.ifBlank { pluginId },
                        group = group,
                    )
                    if (PyLoader.install(pluginId, draft.code, meta)) {
                        pyPlugins.add(Triple("py", "PY:$pluginId", meta.name))
                    }
                }

                draft.isBook -> {
                    val obj = draft.json.deepCopy()
                    obj.addProperty("bookSourceName", name)
                    if (group.isNotEmpty()) obj.addProperty("bookSourceGroup", group)
                    else obj.remove("bookSourceGroup")
                    runCatching { GSON.fromJson(obj, BookSource::class.java) }
                        .getOrNull()?.let { books.add(it) }
                }

                else -> {
                    val obj = draft.json.deepCopy()
                    obj.addProperty("sourceName", name)
                    if (group.isNotEmpty()) obj.addProperty("sourceGroup", group)
                    else obj.remove("sourceGroup")
                    runCatching { GSON.fromJson(obj, RssSource::class.java) }
                        .getOrNull()?.let { rssSources.add(it) }
                }
            }
        }
        val total = books.size + rssSources.size + pyPlugins.size
        if (total == 0) {
            message = "导入失败：内容格式不正确"
            return
        }
        if (books.isNotEmpty()) SourceHelp.insertBookSource(*books.toTypedArray())
        if (rssSources.isNotEmpty()) SourceHelp.insertRssSource(*rssSources.toTypedArray())
        val firstNotice = books.firstOrNull()?.let {
            Triple("book", "BOOK:${it.bookSourceUrl}", it.bookSourceName)
        } ?: rssSources.firstOrNull()?.let {
            Triple("rss", "RSS:${it.sourceUrl}", it.sourceName)
        } ?: pyPlugins.firstOrNull()
        firstNotice?.let { (type, key, name) -> onImported(type, key, name, total) }
        onDismiss()
    }

    AppAdaptiveDialog(
        title = if (drafts.isEmpty()) "导入" else "确认导入",
        onDismiss = { if (!loading) onDismiss() },
        buttons = {
            if (drafts.isEmpty()) {
                TextButton(onClick = onDismiss, enabled = !loading) { Text("取消") }
                if (!confirmOnly) {
                    TextButton(onClick = { parseInput() }, enabled = !loading) { Text("解析") }
                }
            } else {
                TextButton(
                    onClick = { checkedKeys = drafts.map { it.key }.toSet() },
                    enabled = !loading,
                ) { Text("全选") }
                TextButton(
                    onClick = {
                        if (confirmOnly) {
                            onDismiss()
                        } else {
                            drafts = emptyList()
                            message = null
                        }
                    },
                    enabled = !loading,
                ) { Text(if (confirmOnly) "取消" else "返回") }
                TextButton(onClick = { confirmImport() }, enabled = !loading) { Text("导入") }
            }
        },
        content = {
            Column(
                modifier = if (drafts.isEmpty()) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                },
            ) {
                if (drafts.isEmpty()) {
                    if (confirmOnly) {
                        Text(
                            text = "未识别到书源、订阅源或 py 源",
                            style = MaterialTheme.typography.bodySmall,
                            color = pageSecondaryTextColor(),
                        )
                    } else {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth().height(140.dp),
                            label = { Text("粘贴链接或书源/订阅源/py 源内容") },
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                onDismiss()
                                onLocalImportRequested()
                            },
                            enabled = !loading,
                        ) {
                            Icon(
                                painter = AppIcons.painter("ic_import"),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text("  本地导入", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                } else {
                    Text(
                        text = "识别到 ${drafts.size} 个源（已有 ${existingKeys.size} 个，勾选可覆盖导入）",
                        style = MaterialTheme.typography.bodySmall,
                        color = pageSecondaryTextColor(),
                    )
                    drafts.forEachIndexed { index, draft ->
                        val checked = draft.key in checkedKeys
                        val isExisting = draft.key in existingKeys
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = when {
                                            draft.isPy -> "Py 源 ${index + 1}"
                                            draft.isBook -> "书源 ${index + 1}"
                                            else -> "订阅源 ${index + 1}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    if (isExisting) {
                                        Text(
                                            text = " · 已有（勾选覆盖）",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = pageSecondaryTextColor(),
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = draft.name,
                                    onValueChange = { value ->
                                        checkedKeys = checkedKeys + draft.key
                                        drafts = drafts.map {
                                            if (it.key == draft.key) it.copy(name = value) else it
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                        .onFocusChanged { focus ->
                                            // 点击或聚焦输入框即自动勾选该源
                                            if (focus.isFocused) checkedKeys = checkedKeys + draft.key
                                        },
                                    singleLine = true,
                                    label = { Text("名称") },
                                    leadingIcon = {
                                        ImportCheckCircle(
                                            checked = checked,
                                            onCheckedChange = { next ->
                                                checkedKeys = if (next) checkedKeys + draft.key else checkedKeys - draft.key
                                            },
                                        )
                                    },
                                )
                                Box {
                                    OutlinedTextField(
                                        value = draft.group,
                                        onValueChange = { value ->
                                            checkedKeys = checkedKeys + draft.key
                                            drafts = drafts.map {
                                                if (it.key == draft.key) it.copy(group = value) else it
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                            .onFocusChanged { focus ->
                                                if (focus.isFocused) checkedKeys = checkedKeys + draft.key
                                            },
                                        singleLine = true,
                                        label = { Text("分组") },
                                        trailingIcon = {
                                            IconButton(onClick = { expandedGroupKey = draft.key }) {
                                                Icon(AppIcons.ArrowDropDown, contentDescription = "选择分组")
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
    )
}

@Composable
private fun ImportCheckCircle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Box(
        modifier = Modifier
            .padding(end = 8.dp)
            .size(22.dp)
            .clickable { onCheckedChange(!checked) }
            .clip(CircleShape)
            .border(
                width = 1.5.dp,
                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .background(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

private fun parseImportContent(
    content: String,
    keyProvider: () -> Int,
): List<ImportSourceDraft> {
    val text = content.trim().removePrefix("\uFEFF")
    if (text.isBlank()) return emptyList()
    val element = runCatching { JsonParser.parseString(text) }.getOrNull()
    if (element !is JsonObject && element !is JsonArray && isPySourceText(text)) {
        return listOf(buildPyDraft(text, "plugin", "", keyProvider()))
    }
    val objects = when (element) {
        is JsonArray -> element.filterIsInstance<JsonObject>()
        is JsonObject -> listOf(element)
        else -> return emptyList()
    }
    return objects.mapNotNull { obj ->
        when {
            obj.has("bookSourceUrl") -> ImportSourceDraft(
                key = keyProvider(),
                isBook = true,
                json = obj.deepCopy(),
                name = obj.stringField("bookSourceName"),
                group = obj.stringField("bookSourceGroup"),
            )

            obj.has("sourceUrl") -> ImportSourceDraft(
                key = keyProvider(),
                isBook = false,
                json = obj.deepCopy(),
                name = obj.stringField("sourceName"),
                group = obj.stringField("sourceGroup"),
            )

            else -> null
        }
    }
}

/** 判断文本是否为 py 插件源码（JSON 优先，避免误判） */
fun isPySourceText(content: String): Boolean {
    val text = content.trim().removePrefix("\uFEFF")
    if (text.isBlank()) return false
    val element = runCatching { JsonParser.parseString(text) }.getOrNull()
    if (element is JsonObject || element is JsonArray) return false
    val head = text.take(300)
    return head.startsWith("#!") || head.contains("def ") || head.contains("import ") ||
        head.contains("class ") || head.contains("@app")
}

/** 从 py 源码前 100 行解析 `# name: xxx` 或 `# 插件名称：xxx` */
private fun parsePyCommentName(content: String): String? {
    val regex = Regex("^#\\s*(?:name|插件名称)\\s*[:：]\\s*(.+)$", RegexOption.IGNORE_CASE)
    content.lineSequence().take(100).forEach { line ->
        val name = regex.find(line.trim())?.groupValues?.getOrNull(1)?.trim()
        if (!name.isNullOrEmpty()) return name
    }
    return null
}

/** 构造 py 源确认草稿，供本地导入 / 文件关联统一弹窗使用 */
fun buildPyDraft(code: String, pluginId: String, group: String, key: Int): ImportSourceDraft =
    ImportSourceDraft(
        key = key,
        isBook = false,
        json = JsonObject(),
        name = parsePyCommentName(code) ?: pluginId,
        group = group,
        isPy = true,
        pluginId = pluginId.ifBlank { "plugin" },
        code = code,
    )

data class ImportSourceDraft(
    val key: Int,
    val isBook: Boolean,
    val json: JsonObject = JsonObject(),
    val name: String,
    val group: String,
    val isPy: Boolean = false,
    val pluginId: String = "",
    val code: String = "",
)

data class ImportedSourceNotice(
    val type: String,
    val key: String,
    val name: String,
    val count: Int = 1,
)

private fun JsonObject.stringField(name: String): String {
    val value = get(name) ?: return ""
    return if (value.isJsonPrimitive) value.asString else ""
}

private suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
    okHttpClient.newBuilder()
        .callTimeout(6, TimeUnit.SECONDS)
        .build()
        .newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                .build(),
        )
        .execute().use { resp ->
            require(resp.isSuccessful) { "HTTP ${resp.code}" }
            val body = resp.body?.string().orEmpty()
            // 部分站点对无扩展名地址返回 JSON，这里按内容而非地址判断
            if (body.isBlank()) error("内容为空")
            body
        }
}

/**
 * 并行抓取链接内容；若抓到的是网页（例如分享页、网盘页、仓库首页），
 * 再从网页里提取 json / txt / py 直链补抓一层，避免只拿到 HTML。
 */
private suspend fun fetchSourceContents(urls: List<String>): List<String> =
    withContext(Dispatchers.IO) {
        val direct = urls.filter { SourceLinkExtractor.isDirectSourceLink(it) }.ifEmpty { urls }
        val first = coroutineScope {
            direct.map { url -> async { runCatching { fetchText(url) }.getOrNull() } }.awaitAll()
        }.filterNotNull()
        val sources = first.filter { !SourceLinkExtractor.looksLikeHtml(it) }
        // 网页里继续找直链（最多补抓 5 个，且排除已抓过的地址）
        val fetched = direct.toHashSet()
        val nested = first.asSequence()
            .filter { SourceLinkExtractor.looksLikeHtml(it) }
            .flatMap { SourceLinkExtractor.extractSorted(it).asSequence() }
            .filter { !isPrivateNetworkHost(it) && fetched.add(it) }
            .take(5)
            .toList()
        if (nested.isEmpty()) return@withContext sources
        val second = coroutineScope {
            nested.map { url -> async { runCatching { fetchText(url) }.getOrNull() } }.awaitAll()
        }.filterNotNull()
        sources + second.filterNot { SourceLinkExtractor.looksLikeHtml(it) }
    }

/** 丢弃指向内网 / 本机的地址，避免粘贴内容触发对局域网的请求 */
private fun isPrivateNetworkHost(url: String): Boolean {
    val host = url.substringAfter("://", "").substringBefore('/').substringBefore(':')
    return host == "localhost" || host.startsWith("127.") || host.startsWith("10.") ||
        host.startsWith("192.168.") || host.startsWith("0.") || host.endsWith(".local")
}

