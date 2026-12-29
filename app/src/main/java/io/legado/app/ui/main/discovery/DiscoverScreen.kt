package io.legado.app.ui.main.discovery

import io.legado.app.ui.widget.icons.AppIcons

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.RssStar
import io.legado.app.data.entities.SearchBook
import io.legado.app.constant.AppPattern
import io.legado.app.constant.PreferKey
import io.legado.app.constant.AppLog
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.WebCacheManager
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.TopBarConfig
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.http.text
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_INJECTION
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_URL
import io.legado.app.help.webView.WebJsExtensions.Companion.basicJs
import io.legado.app.help.webView.WebJsExtensions.Companion.nameBasic
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebJsExtensions.Companion.nameUrl
import io.legado.app.lib.theme.eInkGrayscale
import io.legado.app.ui.main.discovery.explore.DiscoverExploreKindsController
import io.legado.app.ui.main.discovery.explore.ExploreSettingsDialog
import io.legado.app.ui.main.discovery.explore.buildDiscoverGroupSpecs
import io.legado.app.ui.main.discovery.explore.buildDiscoverSettingItems
import io.legado.app.ui.main.discovery.explore.isLoadableTag
import io.legado.app.ui.main.homepage.PyHomepageViewModel
import io.legado.app.ui.theme.AppDimens
import io.legado.app.ui.theme.pageContentBackgroundColor
import io.legado.app.ui.theme.pageSecondaryTextColor
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.theme.pageTopBarColors
import io.legado.app.ui.association.ImportedSourcePromptDialogFragment
import io.legado.app.ui.main.homepage.HomepageImportDialog
import io.legado.app.ui.main.homepage.ImportedSourceNotice
import io.legado.app.ui.rss.favorites.RssFavoritesActivity
import io.legado.app.ui.widget.compose.TopBarCustomIcons
import io.legado.app.ui.widget.compose.TopBarIcon
import io.legado.app.ui.widget.compose.TopBarIconEditorActivity
import io.legado.app.ui.widget.compose.TopBarIconKind
import io.legado.app.ui.widget.compose.TopBarIconScope
import io.legado.app.ui.widget.components.AppBookCover
import io.legado.app.ui.widget.components.AppImage
import io.legado.app.ui.widget.components.FlexWrapItemSpec
import io.legado.app.ui.widget.components.ModernTagBar
import io.legado.app.ui.widget.components.dialog.AppTagGridDialog
import io.legado.app.ui.widget.number.NumberPickerDialog
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.isTrue
import io.legado.app.utils.openUrl
import io.legado.app.utils.putPrefInt
import io.legado.app.help.webView.WebViewJsDialogHelper
import io.legado.app.ui.association.OnLineImportActivity
import com.script.rhino.runScriptWithContext
import kotlin.coroutines.EmptyCoroutineContext
import io.legado.app.utils.splitNotBlank
import splitties.init.appCtx
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private enum class DiscoverLayout(val prefValue: Int, val label: String) {
    GRID(0, "三列网格"),
    LIST(1, "单列列表"),
    CARDS(2, "双列大图");

    fun next(): DiscoverLayout = when (this) {
        LIST -> CARDS
        CARDS -> GRID
        GRID -> LIST
    }

    companion object {
        fun fromPref(value: Int): DiscoverLayout = entries.firstOrNull { it.prefValue == value } ?: GRID
    }
}

private val DiscoverLayout.columns: Int
    get() = when (this) {
        DiscoverLayout.LIST -> 1
        DiscoverLayout.CARDS -> 2
        DiscoverLayout.GRID -> 3
    }

private val DiscoverLayout.horizontalSpacing: Dp
    get() = if (this == DiscoverLayout.CARDS) 10.dp else 8.dp

private val DiscoverLayout.verticalSpacing: Dp
    get() = when (this) {
        DiscoverLayout.LIST -> 6.dp
        DiscoverLayout.CARDS -> 12.dp
        DiscoverLayout.GRID -> 4.dp
    }

private val GridTitleLineHeight = 16.sp

@Composable
private fun DiscoverLayout.resolvedVerticalSpacing(): Dp {
    return verticalSpacing
}

private fun DiscoverLayout.contentPadding(bottomPadding: Dp): PaddingValues = PaddingValues(
    start = if (this == DiscoverLayout.CARDS) 10.dp else 8.dp,
    end = if (this == DiscoverLayout.CARDS) 10.dp else 8.dp,
    top = 2.dp,
    bottom = 8.dp + bottomPadding,
)

@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    bookViewModel: DiscoverBookViewModel,
    rssViewModel: DiscoverRssViewModel,
    pyViewModel: PyHomepageViewModel,
    bottomPaddingPx: Int,
    scrollToTopRequest: Int,
    scrollPositionCache: MutableMap<String, Int>,
    suppressRssPreload: Boolean = false,
    onSearchRequested: () -> Unit,
    onSettingsRequested: () -> Unit,
    onEditRequested: (DiscoverSourceItem) -> Unit,
    onImportRequested: () -> Unit,
    onLocalImportRequested: () -> Unit,
    onNetworkImportRequested: (Int, String) -> Unit,
    onExportSourceRequested: (DiscoverSourceItem) -> Unit,
    onStartHtmlVisibilityChanged: (Boolean) -> Unit,
    onReturnToHome: () -> Unit,
    onLoginRequested: (DiscoverSourceItem) -> Unit,
    onHomeSourceTapped: (DiscoverSourceItem) -> Unit,
    onRssSourceTapped: (DiscoverSourceItem) -> Unit,
    onBookTapped: (SearchBook) -> Unit,
    onArticleTapped: (RssArticle, String, List<RssArticle>, Pair<String, String>?, String?, Int) -> Unit,
) {
    var showSourceMenu by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showNetworkImportDialog by remember { mutableStateOf(false) }
    var showHomepageImportDialog by remember { mutableStateOf(false) }
    var showDiagnosisDialog by remember { mutableStateOf(false) }
    var showExploreSettings by remember { mutableStateOf(false) }
    var networkImportUrl by remember { mutableStateOf("") }
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val currentSource by viewModel.currentSource.collectAsStateWithLifecycle()
    val currentSourceName by viewModel.currentSourceName.collectAsStateWithLifecycle()
    val loginVisible by viewModel.loginVisible.collectAsStateWithLifecycle()
    val homeSources by pyViewModel.sources.collectAsStateWithLifecycle()
    val selected = currentSource
    var startHtmlOnHomePage by remember { mutableStateOf(true) }
    var startHtmlPageUrl by remember { mutableStateOf<String?>(null) }
    var startHtmlPageTitle by remember { mutableStateOf<String?>(null) }
    var startHtmlExistingStar by remember { mutableStateOf<RssStar?>(null) }
    var favoriteRevision by remember { mutableIntStateOf(0) }
    var showFavoriteDialog by remember { mutableStateOf(false) }
    var layout by remember {
        mutableStateOf(DiscoverLayout.fromPref(appCtx.getPrefInt(PreferKey.discoverLayout, 0)))
    }
    val context = LocalContext.current
    val topBarColors = pageTopBarColors()
    val topBarConfig = remember(topBarColors) {
        TopBarConfig.currentConfig(context, AppConfig.isNightTheme)
    }
    val filtersExpandedByDefault = if (topBarConfig.style == TopBarConfig.STYLE_REGULAR) {
        topBarConfig.expandFiltersByDefault
    } else {
        true
    }
    val scope = rememberCoroutineScope()
    val kindsController = remember(selected?.url) {
        DiscoverExploreKindsController(context as? AppCompatActivity, scope) { url ->
            bookViewModel.reloadKinds(url)
        }
    }
    DisposableEffect(kindsController) {
        onDispose { kindsController.saveInfoMaps() }
    }
    val settingKinds = remember(bookViewModel.tagModel, selected?.type) {
        if (selected?.type == DiscoverSourceType.BOOK) {
            buildDiscoverSettingItems(bookViewModel.tagModel.items).map { it.kind }
        } else {
            emptyList()
        }
    }
    val pageInfo = when {
        selected?.type == DiscoverSourceType.BOOK -> bookViewModel.page
        selected?.type == DiscoverSourceType.RSS && selected.startHtml.isNullOrBlank() -> rssViewModel.page
        selected?.type == DiscoverSourceType.HOME -> pyViewModel.currentPage
        else -> 0
    }
    val openPagePicker: () -> Unit = {
        val current = pageInfo
        NumberPickerDialog(context)
            .setTitle("选择页数")
            .setMinValue(1)
            .setMaxValue(999)
            .setValue(current)
            .show { target ->
                if (target == current) return@show
                when (selected?.type) {
                    DiscoverSourceType.BOOK -> bookViewModel.skipToPage(target)
                    DiscoverSourceType.RSS -> rssViewModel.skipToPage(target)
                    DiscoverSourceType.HOME -> if (pyViewModel.selectedCategoryId.isNotEmpty()) {
                        pyViewModel.loadCategory(pyViewModel.selectedSourceId, pyViewModel.selectedCategoryId, target)
                    }
                    else -> Unit
                }
            }
    }

    LaunchedEffect(homeSources) {
        viewModel.refresh()
    }
    // 以稳定的源 key 驱动加载，避免 homeSources 或源对象重建引发重复 selectStartHtml，
    // 进而造成 WebView 重建与概率白屏。
    LaunchedEffect(selected?.key, suppressRssPreload) {
        // suppressRssPreload 仅用于抑制传统订阅源的分类预加载；
        // startHtml / singleUrl 由发现页内嵌承载，不能因此跳过加载，否则整页白板。
        val suppressForTraditionalRss = suppressRssPreload &&
            selected?.type == DiscoverSourceType.RSS &&
            selected.startHtml.isNullOrBlank() && !selected.singleUrl
        if (suppressForTraditionalRss) return@LaunchedEffect
        onStartHtmlVisibilityChanged(selected?.type == DiscoverSourceType.RSS && !selected.startHtml.isNullOrBlank())
        selected?.let { source ->
            when (source.type) {
                DiscoverSourceType.BOOK -> bookViewModel.selectSource(source.url)
                DiscoverSourceType.RSS -> {
                    if (!source.startHtml.isNullOrBlank()) rssViewModel.selectStartHtml(source.url)
                    else rssViewModel.selectSource(source.url)
                }
                DiscoverSourceType.HOME -> {
                    if (homeSources.any { it.id == source.id }) onHomeSourceTapped(source)
                }
            }
        }
    }

    // 分类浏览位置记录仅在当前源发现有效：切换源后清空全部缓存
    LaunchedEffect(selected?.key) {
        scrollPositionCache.clear()
        startHtmlOnHomePage = true
        startHtmlPageUrl = null
        startHtmlPageTitle = null
        startHtmlExistingStar = null
        showFavoriteDialog = false
    }
    LaunchedEffect(selected?.key, startHtmlOnHomePage, startHtmlPageUrl, favoriteRevision) {
        val source = selected
        val pageUrl = startHtmlPageUrl
        startHtmlExistingStar = if (
            source?.type == DiscoverSourceType.RSS &&
            !startHtmlOnHomePage &&
            !pageUrl.isNullOrBlank()
        ) {
            withContext(IO) { appDb.rssStarDao.get(source.url, pageUrl) }
        } else {
            null
        }
    }

    // 诊断只针对影视列表源（py），书源/订阅源不在范围内
    val diagnosisAvailable = selected?.type == DiscoverSourceType.HOME &&
        homeSources.any { it.id == selected.id && it.type != "web" }
    val inlineStartHtmlSelected = selected?.type == DiscoverSourceType.RSS && !selected.startHtml.isNullOrBlank()
    Column(Modifier.fillMaxSize().background(
        if (inlineStartHtmlSelected) Color.Transparent else pageContentBackgroundColor(),
    )) {
        val actionContainerSize = maxOf(TopBarConfig.actionContainerSize(context), TopBarCustomIcons.iconSize + 8f).dp
        val actionIconSize = TopBarCustomIcons.iconSize.dp
        val refreshCurrentSource: () -> Unit = {
            val source = selected
            when (source?.type) {
                DiscoverSourceType.BOOK -> bookViewModel.retry()
                DiscoverSourceType.RSS -> {
                    if (!source.startHtml.isNullOrBlank()) {
                        rssViewModel.selectStartHtml(source.url, force = true)
                    } else {
                        rssViewModel.selectSource(source.url, force = true)
                    }
                }
                DiscoverSourceType.HOME -> {
                    onHomeSourceTapped(source)
                    pyViewModel.refreshCurrent()
                }

                else -> Unit
            }
        }
        Box(
            modifier = Modifier
                .pageTopBarBackground(topBarColors)
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selected?.type == DiscoverSourceType.RSS) {
                    IconButton(
                        onClick = { if (!viewModel.backSource()) onReturnToHome() },
                        modifier = Modifier.size(actionContainerSize),
                    ) {
                        TopBarIcon(
                            kind = TopBarIconKind.ARROW_BACK,
                            contentDescription = "返回",
                            modifier = Modifier.size(actionIconSize),
                            tint = topBarColors.contentColor,
                            scope = TopBarIconScope.DISCOVER,
                        )
                    }
                }
                Row(
                    modifier = Modifier.weight(1f).clickable { showSourceMenu = true }
                        .padding(start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                        Text(
                            currentSourceName.let { if (it.length > 10) it.take(10) + "..." else it },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = topBarColors.contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TopBarIcon(
                            kind = TopBarIconKind.ARROW_DROP,
                            contentDescription = "切换源",
                            modifier = Modifier.size(20.dp),
                            tint = topBarColors.contentColor,
                            scope = TopBarIconScope.DISCOVER,
                        )
                }
                IconButton(
                    onClick = refreshCurrentSource,
                    modifier = Modifier.size(actionContainerSize),
                ) {
                    TopBarIcon(
                        kind = TopBarIconKind.REFRESH,
                        contentDescription = "刷新",
                        modifier = Modifier.size(actionIconSize),
                        tint = topBarColors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
                IconButton(
                    onClick = onSearchRequested,
                    modifier = Modifier.size(actionContainerSize),
                ) {
                    TopBarIcon(
                        kind = TopBarIconKind.SEARCH,
                        contentDescription = "搜索",
                        modifier = Modifier.size(actionIconSize),
                        tint = topBarColors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
                if (loginVisible) {
                    IconButton(
                        onClick = { selected?.let(onLoginRequested) },
                        modifier = Modifier.size(actionContainerSize),
                    ) {
                        TopBarIcon(
                            kind = TopBarIconKind.PERSON,
                            contentDescription = "登录",
                            modifier = Modifier.size(actionIconSize),
                            tint = topBarColors.contentColor,
                            scope = TopBarIconScope.DISCOVER,
                        )
                    }
                }
                if (selected?.type == DiscoverSourceType.RSS) {
                    val source = selected
                    val isStartHtmlArticle = !source.startHtml.isNullOrBlank() && !startHtmlOnHomePage
                    val canFavoriteArticle = !startHtmlOnHomePage && !startHtmlPageUrl.isNullOrBlank()
                    val rssFavoriteKind = if (isStartHtmlArticle && startHtmlExistingStar != null) {
                        TopBarIconKind.STAR_FILLED
                    } else {
                        TopBarIconKind.STAR
                    }
                    IconButton(
                        onClick = {
                            if (canFavoriteArticle) {
                                showFavoriteDialog = true
                            } else {
                                context.startActivity(
                                    Intent(context, RssFavoritesActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier.size(actionContainerSize),
                    ) {
                        TopBarIcon(
                            kind = rssFavoriteKind,
                            contentDescription = stringResource(R.string.favorite),
                            modifier = Modifier.size(actionIconSize),
                            tint = topBarColors.contentColor,
                            scope = TopBarIconScope.DISCOVER,
                        )
                    }
                }
                if (selected?.type == DiscoverSourceType.BOOK && settingKinds.isNotEmpty()) {
                    IconButton(
                        onClick = { showExploreSettings = true },
                        modifier = Modifier.size(actionContainerSize),
                    ) {
                        TopBarIcon(
                            kind = TopBarIconKind.TUNE,
                            contentDescription = "设置",
                            modifier = Modifier.size(actionIconSize),
                            tint = topBarColors.contentColor,
                            scope = TopBarIconScope.DISCOVER,
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { showSettingsMenu = true },
                        modifier = Modifier.size(actionContainerSize),
                    ) {
                        TopBarIcon(
                            kind = TopBarIconKind.MORE,
                            contentDescription = "更多",
                            modifier = Modifier.size(actionIconSize),
                            tint = topBarColors.contentColor,
                            scope = TopBarIconScope.DISCOVER,
                        )
                    }
                    DropdownMenu(
                        expanded = showSettingsMenu,
                        onDismissRequest = { showSettingsMenu = false },
                    ) {
                        if (pageInfo > 0) {
                            DropdownMenuItem(text = { Text("第${pageInfo}页") }, onClick = {
                                showSettingsMenu = false
                                openPagePicker()
                            })
                        }
                        if (inlineStartHtmlSelected) {
                            DropdownMenuItem(text = { Text("刷新") }, onClick = {
                                showSettingsMenu = false
                                selected?.let { rssViewModel.selectStartHtml(it.url, force = true) }
                            })
                        } else {
                            DropdownMenuItem(text = { Text("切换布局") }, onClick = {
                                showSettingsMenu = false
                                val next = layout.next()
                                layout = next
                                appCtx.putPrefInt(PreferKey.discoverLayout, next.prefValue)
                            })
                        }
                        if (selected?.type == DiscoverSourceType.BOOK || selected?.type == DiscoverSourceType.RSS) {
                            DropdownMenuItem(text = { Text("编辑源") }, onClick = {
                                showSettingsMenu = false
                                selected?.let(onEditRequested)
                            })
                        }
                        if (selected?.type == DiscoverSourceType.RSS) {
                            DropdownMenuItem(text = { Text("导出订阅源") }, onClick = {
                                showSettingsMenu = false
                                selected?.let(onExportSourceRequested)
                            })
                        }
                        DropdownMenuItem(text = { Text("源管理") }, onClick = {
                            showSettingsMenu = false
                            onSettingsRequested()
                        })
                        DropdownMenuItem(text = { Text("本地导入") }, onClick = {
                            showSettingsMenu = false
                            onImportRequested()
                        })
                        DropdownMenuItem(text = { Text("网络导入") }, onClick = {
                            showSettingsMenu = false
                            networkImportUrl = ""
                            showHomepageImportDialog = true
                        })
                        if (selected?.type == DiscoverSourceType.BOOK) {
                            DropdownMenuItem(text = { Text("导出书源") }, onClick = {
                                showSettingsMenu = false
                                selected?.let(onExportSourceRequested)
                            })
                        }
                        if (diagnosisAvailable) {
                            DropdownMenuItem(text = { Text("诊断当前源") }, onClick = {
                                showSettingsMenu = false
                                pyViewModel.diagnoseCurrentSource()
                                showDiagnosisDialog = true
                            })
                        }
                        DropdownMenuItem(
                            text = { Text("图标管理") },
                            onClick = {
                                showSettingsMenu = false
                                TopBarIconEditorActivity.start(context, TopBarIconEditorActivity.GROUP_DISCOVER)
                            },
                        )
                        DropdownMenuItem(text = { Text("弹幕 API 配置") }, onClick = {
                            showSettingsMenu = false
                            pyViewModel.showDanmakuApiDialog = true
                        })
                    }
                }
            }
        }

        SourcePickerDialog(
            visible = showSourceMenu,
            sources = sources,
            currentSource = selected,
            onDismiss = { showSourceMenu = false },
            onSelected = { source ->
                showSourceMenu = false
                viewModel.selectSource(source.key)
            },
            onRssSelected = { source ->
                showSourceMenu = false
                onRssSourceTapped(source)
            },
        )

        if (showExploreSettings && selected?.type == DiscoverSourceType.BOOK && settingKinds.isNotEmpty()) {
            ExploreSettingsDialog(
                sourceUrl = selected.url,
                items = settingKinds,
                controller = kindsController,
                onRefresh = { bookViewModel.reloadKinds() },
                onDismiss = { showExploreSettings = false },
            )
        }

        key(selected?.key) {
            val sourceScope = selected?.key.orEmpty()
            when (selected?.type) {
                DiscoverSourceType.BOOK -> BookContent(bookViewModel, bottomPaddingPx, scrollToTopRequest, scrollPositionCache, sourceScope, layout, filtersExpandedByDefault, onBookTapped)
                DiscoverSourceType.RSS -> {
                    if (suppressRssPreload && selected.startHtml.isNullOrBlank() && !selected.singleUrl) {
                        Box(Modifier.fillMaxSize())
                    } else {
                    val isSinglePage = selected.singleUrl && selected.startHtml.isNullOrBlank()
                    if (!selected.startHtml.isNullOrBlank() || isSinglePage) {
                        val html = rssViewModel.startHtml
                        val source = rssViewModel.startHtmlSource
                        val singlePageUrl = rssViewModel.singleUrlPageUrl
                            ?.takeIf { rssViewModel.startHtmlSource?.sourceUrl == selected.url }
                        val ready = source != null && source.sourceUrl == selected.url &&
                            if (isSinglePage) singlePageUrl != null else html != null
                        if (!ready) {
                            if (rssViewModel.error != null) {
                                EmptyBox("加载失败，请重试") {
                                    if (isSinglePage) rssViewModel.selectSource(selected.url, force = true)
                                    else rssViewModel.selectStartHtml(selected.url)
                                }
                            } else {
                                PageLoadingIndicator()
                            }
                        } else {
                            RssStartHtmlContent(
                                source!!, if (isSinglePage) "" else html.orEmpty(),
                                rssViewModel.startHtmlUserAgent, rssViewModel.startHtmlCookie,
                                reloadKey = rssViewModel.startHtmlRevision,
                                onClose = {
                                    if (!viewModel.backSource()) onReturnToHome()
                                },
                                pageUrl = if (isSinglePage) singlePageUrl else null,
                                headers = rssViewModel.startHtmlHeaders,
                                onPageStateChanged = { isHome, pageUrl, pageTitle ->
                                    startHtmlOnHomePage = isHome
                                    startHtmlPageUrl = if (isHome) null else pageUrl
                                    startHtmlPageTitle = if (isHome) null else pageTitle
                                },
                            )
                        }
                    } else {
                        RssContent(rssViewModel, bottomPaddingPx, scrollToTopRequest, scrollPositionCache, sourceScope, layout, onArticleTapped)
                    }
                    }
                }
                DiscoverSourceType.HOME -> HomeContent(pyViewModel, bottomPaddingPx, scrollToTopRequest, scrollPositionCache, sourceScope, layout, filtersExpandedByDefault)
                null -> EmptyBox("暂无可用源\n点击设置，导入书源、订阅源或首页源")
            }
        }
    }

    if (pyViewModel.showImportDialog) {
        var importName by remember(pyViewModel.importUri) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = pyViewModel::cancelImport,
            title = { Text("导入源") },
            text = {
                OutlinedTextField(
                    value = importName,
                    onValueChange = { importName = it },
                    label = { Text(pyViewModel.importDefaultName.ifBlank { "名称" }) },
                    supportingText = { Text("自定义名称，留空使用文件名") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = { pyViewModel.confirmImportName(importName) }) { Text("导入") }
            },
            dismissButton = { TextButton(onClick = pyViewModel::cancelImport) { Text("取消") } },
        )
    }
    if (pyViewModel.showDanmakuApiDialog) {
        var url by remember { mutableStateOf(pyViewModel.danmakuApiUrl) }
        AlertDialog(
            onDismissRequest = { pyViewModel.showDanmakuApiDialog = false },
            title = { Text("LogVar 弹幕服务器") },
            text = {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("弹幕 API 地址") },
                    supportingText = { Text("兼容弹弹play API，留空关闭弹幕检索") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pyViewModel.saveDanmakuApiUrl(url)
                    pyViewModel.showDanmakuApiDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { pyViewModel.showDanmakuApiDialog = false }) { Text("取消") }
            },
        )
    }
    if (showDiagnosisDialog) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { showDiagnosisDialog = false },
            title = { Text(if (pyViewModel.diagnosisRunning) "诊断中…" else "源诊断报告") },
            text = {
                if (pyViewModel.diagnosisRunning) {
                    Text("正在探测 home → detail → play → search，请稍候…")
                } else {
                    Text(
                        text = pyViewModel.diagnosisReport.ifBlank { "暂无诊断结果" },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = !pyViewModel.diagnosisRunning && pyViewModel.diagnosisReport.isNotBlank(), onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("源诊断报告", pyViewModel.diagnosisReport))
                    Toast.makeText(context, "报告已复制", Toast.LENGTH_SHORT).show()
                }) { Text("复制") }
            },
            dismissButton = {
                TextButton(onClick = { showDiagnosisDialog = false }) { Text("关闭") }
            },
        )
    }
    if (showNetworkImportDialog) {
        AlertDialog(
            onDismissRequest = { showNetworkImportDialog = false },
            title = { Text("网络导入") },
            text = {
                OutlinedTextField(
                    value = networkImportUrl,
                    onValueChange = { networkImportUrl = it },
                    label = { Text("书源或订阅源链接") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Row {
                    TextButton(enabled = networkImportUrl.isNotBlank(), onClick = {
                        showNetworkImportDialog = false
                        onNetworkImportRequested(0, networkImportUrl.trim())
                    }) { Text("导入书源") }
                    TextButton(enabled = networkImportUrl.isNotBlank(), onClick = {
                        showNetworkImportDialog = false
                        onNetworkImportRequested(1, networkImportUrl.trim())
                    }) { Text("导入订阅源") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showNetworkImportDialog = false }) { Text("取消") }
            },
        )
    }
    if (showHomepageImportDialog) {
        HomepageImportDialog(
            onDismiss = { showHomepageImportDialog = false },
            onImported = { type, key, name, count ->
                showHomepageImportDialog = false
                viewModel.refresh()
                (context as? androidx.appcompat.app.AppCompatActivity)?.let { activity ->
                    ImportedSourcePromptDialogFragment.show(
                        activity.supportFragmentManager,
                        ImportedSourceNotice(type, key, name, count),
                    )
                }
            },
            onLocalImportRequested = onLocalImportRequested,
        )
    }
    if (showFavoriteDialog) {
        val source = selected
        val pageUrl = startHtmlPageUrl
        if (source != null && source.type == DiscoverSourceType.RSS && !pageUrl.isNullOrBlank()) {
            FavoriteArticleDialog(
                sourceName = source.name,
                pageUrl = pageUrl,
                pageTitle = startHtmlPageTitle,
                existingStar = startHtmlExistingStar,
                onDismiss = { showFavoriteDialog = false },
                onDelete = {
                    scope.launch {
                        withContext(IO) { appDb.rssStarDao.delete(source.url, pageUrl) }
                        favoriteRevision++
                        showFavoriteDialog = false
                        Toast.makeText(context, "已取消收藏", Toast.LENGTH_SHORT).show()
                    }
                },
                onConfirm = { name, group ->
                    scope.launch {
                        withContext(IO) {
                            val existing = appDb.rssStarDao.get(source.url, pageUrl)
                            if (existing != null) {
                                appDb.rssStarDao.update(existing.copy(title = name, group = group))
                            } else {
                                appDb.rssStarDao.insert(
                                    RssStar(
                                        origin = source.url,
                                        title = name,
                                        starTime = System.currentTimeMillis(),
                                        link = pageUrl,
                                        group = group,
                                    )
                                )
                            }
                        }
                        favoriteRevision++
                        showFavoriteDialog = false
                        Toast.makeText(context, "已加入收藏", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

@Composable
private fun FavoriteArticleDialog(
    sourceName: String,
    pageUrl: String,
    pageTitle: String?,
    existingStar: RssStar?,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onConfirm: (name: String, group: String) -> Unit,
) {
    val groups by appDb.rssStarDao.flowGroups().collectAsStateWithLifecycle(initialValue = emptyList())
    var name by remember(pageUrl, existingStar) {
        mutableStateOf(
            existingStar?.title?.takeIf { it.isNotBlank() }
                ?: pageTitle?.takeIf { it.isNotBlank() }
                ?: sourceName
        )
    }
    var group by remember(pageUrl, existingStar) {
        mutableStateOf(existingStar?.group?.takeIf { it.isNotBlank() } ?: "默认分组")
    }
    var expandedGroup by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认导入") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "可修改名称和分组",
                    style = MaterialTheme.typography.bodySmall,
                    color = pageSecondaryTextColor(),
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            text = if (existingStar != null) "已收藏" else "订阅源",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            singleLine = true,
                            label = { Text("名称") },
                        )
                        Box {
                            OutlinedTextField(
                                value = group,
                                onValueChange = { group = it },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                singleLine = true,
                                label = { Text("分组") },
                                trailingIcon = {
                                    IconButton(onClick = { expandedGroup = true }) {
                                        Icon(AppIcons.ArrowDropDown, contentDescription = "选择分组")
                                    }
                                },
                            )
                            DropdownMenu(
                                expanded = expandedGroup,
                                onDismissRequest = { expandedGroup = false },
                            ) {
                                groups.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item) },
                                        onClick = {
                                            group = item
                                            expandedGroup = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim(), group.trim().ifBlank { "默认分组" }) },
                enabled = name.isNotBlank(),
            ) { Text("确认") }
        },
        dismissButton = {
            Row {
                if (existingStar != null) {
                    TextButton(onClick = onDelete) { Text("删除收藏") }
                }
                TextButton(onClick = onDismiss) { Text("返回") }
            }
        },
    )
}

/**
 * 切回分类后恢复缓存位置。
 *
 * 分类切换会重建网格并从第一页重新加载，缓存下标可能暂时超过已加载条目数。
 * 此时先把网格滚到已加载末尾，借助自动翻页继续加载，直到目标下标可达再精确定位。
 */
@Composable
private fun RestoreCategoryScroll(
    categoryKey: String?,
    gridState: LazyGridState,
    scrollPositionCache: Map<String, Int>,
    state: () -> Pair<Int, String?>,
) {
    LaunchedEffect(categoryKey) {
        val target = categoryKey ?: return@LaunchedEffect
        val cached = scrollPositionCache[target] ?: return@LaunchedEffect
        if (cached <= 0) return@LaunchedEffect
        repeat(8) {
            val (count, error) = state()
            if (error != null) return@LaunchedEffect
            if (count > cached) {
                gridState.scrollToItem(cached)
                return@LaunchedEffect
            }
            if (count > 0) gridState.scrollToItem(count - 1)
            withTimeoutOrNull(8_000L) {
                snapshotFlow(state).first { (c, e) -> e != null || c > count }
            } ?: return@LaunchedEffect
        }
    }
}

/**
 * 发现页次级分类栏的滚动收起状态。
 * 不对称阈值做滞回，避免网格在临界位置反复展开/收起；
 * 绑定 gridState，切换分类重建状态时自动重置。
 */
@Composable
private fun rememberSecondaryCategoryHidden(gridState: LazyGridState): Boolean {
    var hidden by remember(gridState) { mutableStateOf(false) }
    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.distinctUntilChanged().collect { (index, offset) ->
            hidden = if (hidden) {
                index > 0 || offset > 8
            } else {
                index > 0 || offset > 48
            }
        }
    }
    return hidden
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookContent(
    viewModel: DiscoverBookViewModel,
    bottomPaddingPx: Int,
    scrollToTopRequest: Int,
    scrollPositionCache: MutableMap<String, Int>,
    sourceScope: String,
    layout: DiscoverLayout,
    filtersExpandedByDefault: Boolean,
    onBookTapped: (SearchBook) -> Unit,
) {
    val tagModel = viewModel.tagModel
    val allTagItems = tagModel.items
    val groups = remember(allTagItems) {
        allTagItems.filter { it.isLoadableTag() }.mapNotNull { it.group }.distinct()
    }
    var currentGroup by remember(sourceScope) { mutableStateOf<String?>(null) }
    var groupCollapsed by remember(sourceScope, filtersExpandedByDefault) {
        mutableStateOf(!filtersExpandedByDefault)
    }
    val currentGroupValue = groups.firstOrNull { it == currentGroup } ?: groups.firstOrNull()
    val tagItems = remember(allTagItems, currentGroupValue) {
        allTagItems.filter {
            it.isLoadableTag() && (currentGroupValue == null || it.group == currentGroupValue)
        }
    }
    val groupSpecs = remember(groups, tagModel) {
        buildDiscoverGroupSpecs(groups, tagModel.groupHeaders)
    }
    val tagSpecs = remember(tagItems) {
        tagItems.map { FlexWrapItemSpec(style = it.kind.style()) }
    }
    var showTagPicker by remember { mutableStateOf(false) }
    var showGroupPicker by remember { mutableStateOf(false) }
    val selectedCategory = viewModel.selectedCategory
    val selectGroup: (String?) -> Unit = { group ->
        currentGroup = group
        val groupTags = allTagItems.filter { it.group == group && it.isLoadableTag() }
        if (groupTags.none { it.url == selectedCategory?.second }) {
            groupTags.firstOrNull()?.let { target ->
                viewModel.selectCategory(target.text to target.url.orEmpty())
            }
        }
    }
    val categoryKey = selectedCategory?.let { "book:$sourceScope:$it" }
    // 滚动状态按分类键创建：切换分类时拿到全新状态从顶部开始，避免沿用上一分类的滚动位置
    val gridState = remember(categoryKey) { LazyGridState() }
    val scrollHidden = rememberSecondaryCategoryHidden(gridState)
    val scope = rememberCoroutineScope()
    val showSecondaryBars = !groupCollapsed && !scrollHidden
    var endReached by remember(selectedCategory) { mutableStateOf(false) }
    LaunchedEffect(scrollToTopRequest) { gridState.scrollToItem(0) }
    // 离开分类的瞬间网格会被重建，只有此刻还能读到旧分类的准确下标，因此在这里记录
    DisposableEffect(categoryKey) {
        onDispose {
            categoryKey?.let { scrollPositionCache[it] = gridState.firstVisibleItemIndex }
        }
    }
    RestoreCategoryScroll(categoryKey, gridState, scrollPositionCache) {
        viewModel.books.size to viewModel.error
    }
    LaunchedEffect(viewModel, selectedCategory) {
        snapshotFlow {
            val count = viewModel.books.size
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val shouldLoad = count > 0 && lastVisible >= (count - 7).coerceAtLeast(0) &&
                selectedCategory != null && !endReached && !viewModel.isLoading &&
                !viewModel.isLoadingMore && viewModel.error == null
            shouldLoad to viewModel.page
        }.collect { (shouldLoad, page) ->
            if (shouldLoad) {
                viewModel.loadNextPage()
                snapshotFlow { viewModel.isLoadingMore }.first { !it }
                // An empty response leaves the page unchanged; there is no total-page API.
                if (viewModel.error == null && viewModel.page == page) endReached = true
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // 首行分组栏只有一个分组胶囊时不显示，避免留占位空白
            if (currentGroupValue != null && groups.size > 1) {
                ModernTagBar(
                    items = groups,
                    selectedIndex = groups.indexOf(currentGroupValue),
                    onSelect = { index ->
                        val group = groups.getOrNull(index)
                        if (group == currentGroupValue) {
                            if (scrollHidden) {
                                scope.launch { gridState.animateScrollToItem(0) }
                            } else {
                                groupCollapsed = !groupCollapsed
                            }
                        } else {
                            groupCollapsed = false
                            selectGroup(group)
                        }
                    },
                    onExpand = { showGroupPicker = true },
                    verticalPadding = 0.dp,
                )
            }
            AnimatedVisibility(
                visible = showSecondaryBars,
                enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!groupCollapsed) {
                        ModernTagBar(
                            items = tagItems.map { it.text },
                            selectedIndex = tagItems.indexOfFirst { it.url == selectedCategory?.second },
                            onSelect = { index ->
                                tagItems.getOrNull(index)?.let { item ->
                                    viewModel.selectCategory(item.text to item.url.orEmpty())
                                }
                            },
                            onExpand = { showTagPicker = true },
                            verticalPadding = 0.dp,
                        )
                    }
                }
            }
        }
        PullToRefreshBox(
            isRefreshing = viewModel.isLoading,
            onRefresh = { viewModel.retry() },
            modifier = Modifier.weight(1f),
        ) {
        when {
            viewModel.isLoading && viewModel.books.isEmpty() -> Box(Modifier.fillMaxSize())
            viewModel.error != null && viewModel.books.isEmpty() -> EmptyBox("加载失败，请重试", viewModel::retry)
            viewModel.books.isEmpty() -> EmptyBox("该分类暂无内容")
            else -> {
                val bottomPadding = with(LocalDensity.current) { bottomPaddingPx.toDp() }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(layout.columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = layout.contentPadding(bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(layout.horizontalSpacing),
                    verticalArrangement = Arrangement.spacedBy(layout.resolvedVerticalSpacing()),
                ) {
                    items(viewModel.books, key = { it.bookUrl }) { book ->
                        if (layout == DiscoverLayout.LIST) {
                            DiscoverBookListItem(book, onClick = { onBookTapped(book) })
                        } else if (layout == DiscoverLayout.CARDS) {
                            Column(Modifier.fillMaxWidth().clickable { onBookTapped(book) }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) {
                                    AppBookCover(
                                        modifier = Modifier.fillMaxSize(),
                                        name = book.name,
                                        author = book.author,
                                        coverPath = book.coverUrl,
                                        galleryIdentity = book.bookUrl,
                                        contentDescription = book.name,
                                        sourceOrigin = book.origin,
                                        loadOnlyWifi = AppConfig.loadCoverOnlyWifi,
                                        drawAuthorOverlay = false,
                                    )
                                }
                                Text(book.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                    minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        } else Column(Modifier.fillMaxWidth().clickable { onBookTapped(book) }) {
                            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(8.dp))) {
                                AppBookCover(
                                    modifier = Modifier.fillMaxSize(),
                                    name = book.name,
                                    author = book.author,
                                    coverPath = book.coverUrl,
                                    galleryIdentity = book.bookUrl,
                                    contentDescription = book.name,
                                    sourceOrigin = book.origin,
                                    loadOnlyWifi = AppConfig.loadCoverOnlyWifi,
                                    drawAuthorOverlay = false,
                                )
                                book.author?.takeIf { it.isNotBlank() }?.let { author ->
                                    Box(
                                        Modifier.align(Alignment.TopStart).fillMaxWidth()
                                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)))
                                            .padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 18.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(author, color = Color.White, style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                book.latestChapterTitle?.takeIf { it.isNotBlank() }?.let { chapter ->
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).fillMaxWidth()
                                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                                            .padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 5.dp),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Text(chapter, color = Color.White, style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Text(book.name, style = MaterialTheme.typography.bodySmall.copy(lineHeight = GridTitleLineHeight),
                                minLines = 2, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        if (viewModel.error != null) {
                            RetryMessage("加载失败，请重试", viewModel::loadNextPage)
                        }
                    }
                }
            }
        }
        }
    }
    if (showTagPicker) {
        AppTagGridDialog(
            title = "选择分类",
            options = tagItems.map { it.text },
            selectedIndex = tagItems.indexOfFirst { it.url == selectedCategory?.second },
            onSelect = { index ->
                showTagPicker = false
                tagItems.getOrNull(index)?.let { item ->
                    viewModel.selectCategory(item.text to item.url.orEmpty())
                }
            },
            onDismissRequest = { showTagPicker = false },
            itemSpecs = tagSpecs,
        )
    }
    if (showGroupPicker) {
        AppTagGridDialog(
            title = "选择分组",
            options = groups,
            selectedIndex = groups.indexOf(currentGroupValue),
            onSelect = { index ->
                showGroupPicker = false
                selectGroup(groups.getOrNull(index))
            },
            onDismissRequest = { showGroupPicker = false },
            itemSpecs = groupSpecs,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverBookListItem(
    book: SearchBook,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(AppDimens.exploreShowItemPadding),
    ) {
        AppBookCover(
            modifier = Modifier.size(
                width = AppDimens.exploreShowListCoverWidth,
                height = AppDimens.exploreShowListCoverHeight,
            ),
            name = book.name,
            author = book.author,
            coverPath = book.coverUrl,
            galleryIdentity = book.bookUrl,
            contentDescription = book.name,
            sourceOrigin = book.origin,
            loadOnlyWifi = AppConfig.loadCoverOnlyWifi,
            drawAuthorOverlay = false,
        )
        Column(
            Modifier.padding(start = AppDimens.exploreShowItemPadding)
                .height(AppDimens.exploreShowListCoverHeight),
        ) {
            Text(
                text = book.name,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(AppDimens.exploreShowRowSpacing))
            Text(
                text = stringResource(R.string.author_show, book.author.orEmpty()),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val labels = book.getKindList()
            if (labels.isNotEmpty()) {
                Row(
                    Modifier.padding(top = AppDimens.exploreShowRowSpacing),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.exploreShowLabelSpacing),
                ) {
                    labels.forEach { label ->
                        Text(
                            text = label,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(AppDimens.exploreShowLabelCornerRadius),
                                )
                                .padding(horizontal = AppDimens.exploreShowLabelPaddingHorizontal),
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            book.latestChapterTitle?.takeIf { it.isNotBlank() }?.let { latest ->
                Text(
                    text = stringResource(R.string.lasted_show, latest),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = book.trimIntro(context),
                modifier = Modifier.weight(1f, fill = true).padding(top = AppDimens.exploreShowRowSpacing),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RssContent(
    viewModel: DiscoverRssViewModel,
    bottomPaddingPx: Int,
    scrollToTopRequest: Int,
    scrollPositionCache: MutableMap<String, Int>,
    sourceScope: String,
    layout: DiscoverLayout,
    onArticleTapped: (RssArticle, String, List<RssArticle>, Pair<String, String>?, String?, Int) -> Unit,
) {
    val selectedCategory = viewModel.selectedCategory
    val currentArticles = viewModel.articles
    var retainedArticles by remember(selectedCategory) { mutableStateOf<List<RssArticle>>(emptyList()) }
    LaunchedEffect(currentArticles) {
        if (currentArticles.isNotEmpty()) retainedArticles = currentArticles
    }
    val articles = currentArticles.ifEmpty {
        if (viewModel.isLoading || viewModel.error != null) retainedArticles else emptyList()
    }
    val categoryKey = selectedCategory?.let { "rss:$sourceScope:$it" }
    // 滚动状态按分类键创建：切换分类时拿到全新状态从顶部开始，避免沿用上一分类的滚动位置
    val gridState = remember(categoryKey) { LazyGridState() }
    var endReached by remember(selectedCategory) { mutableStateOf(false) }
    LaunchedEffect(scrollToTopRequest) { gridState.scrollToItem(0) }
    // 离开分类的瞬间网格会被重建，只有此刻还能读到旧分类的准确下标，因此在这里记录
    DisposableEffect(categoryKey) {
        onDispose {
            categoryKey?.let { scrollPositionCache[it] = gridState.firstVisibleItemIndex }
        }
    }
    RestoreCategoryScroll(categoryKey, gridState, scrollPositionCache) {
        viewModel.articles.size to viewModel.error
    }
    LaunchedEffect(viewModel, selectedCategory) {
        snapshotFlow {
            val count = viewModel.articles.size
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val shouldLoad = count > 0 && lastVisible >= (count - 7).coerceAtLeast(0) &&
                !viewModel.nextPageUrl.isNullOrBlank() && !endReached && !viewModel.isLoading &&
                !viewModel.isLoadingMore && viewModel.error == null
            shouldLoad to viewModel.page
        }.collect { (shouldLoad, page) ->
            if (shouldLoad) {
                viewModel.loadNextPage()
                snapshotFlow { viewModel.isLoadingMore }.first { !it }
                // 页码未推进说明没有新内容，与书源翻页结束判定一致
                if (viewModel.error == null && viewModel.page == page) {
                    endReached = true
                }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (viewModel.categories.size > 1) {
            ModernTagBar(
                items = viewModel.categories.map { it.first },
                selectedIndex = viewModel.categories.indexOfFirst { it == viewModel.selectedCategory },
                onSelect = { index ->
                    viewModel.categories.getOrNull(index)?.let { viewModel.selectCategory(it) }
                },
                verticalPadding = 4.dp,
            )
        }
        PullToRefreshBox(
            isRefreshing = viewModel.isLoading,
            onRefresh = { viewModel.retry() },
            modifier = Modifier.weight(1f),
        ) {
        when {
            viewModel.isLoading && articles.isEmpty() -> Box(Modifier.fillMaxSize())
            viewModel.error != null && articles.isEmpty() -> EmptyBox("加载失败，请重试", viewModel::retry)
            articles.isEmpty() -> EmptyBox("该订阅源暂无内容")
            else -> {
                val bottomPadding = with(LocalDensity.current) { bottomPaddingPx.toDp() }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(layout.columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = layout.contentPadding(bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(layout.horizontalSpacing),
                    verticalArrangement = Arrangement.spacedBy(layout.resolvedVerticalSpacing()),
                ) {
                    items(articles, key = { "${it.origin}:${it.sort}:${it.link}" }) { article ->
                        if (layout == DiscoverLayout.LIST) {
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    onArticleTapped(
                                        article, article.origin, articles.toList(), selectedCategory,
                                        viewModel.nextPageUrl, viewModel.page,
                                    )
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    Modifier.size(88.dp).clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    if (!article.image.isNullOrBlank()) {
                                        SourceVideoImage(article.image.orEmpty(), article.title, article.origin.ifBlank { sourceScope })
                                    } else {
                                        Text(
                                            article.title.take(2),
                                            modifier = Modifier.align(Alignment.Center),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = pageSecondaryTextColor(),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(article.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Start)
                                    article.pubDate?.takeIf { it.isNotBlank() }?.let { published ->
                                        Text(published, style = MaterialTheme.typography.bodySmall, color = pageSecondaryTextColor(),
                                            modifier = Modifier.padding(top = 4.dp))
                                    }
                                    val summary = remember(article.description) {
                                        article.description.orEmpty().replace(Regex("<[^>]+>"), " ")
                                            .replace(Regex("\\s+"), " ").trim()
                                    }
                                    if (summary.isNotEmpty()) {
                                        Text(summary, style = MaterialTheme.typography.bodySmall, color = pageSecondaryTextColor(),
                                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                    }
                                }
                            }
                        } else if (layout == DiscoverLayout.CARDS) {
                            Column(Modifier.fillMaxWidth().clickable {
                                onArticleTapped(
                                    article, article.origin, articles.toList(), selectedCategory,
                                    viewModel.nextPageUrl, viewModel.page,
                                )
                            }) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    if (!article.image.isNullOrBlank()) {
                                        SourceVideoImage(article.image.orEmpty(), article.title, article.origin.ifBlank { sourceScope })
                                    } else {
                                        Text(
                                            article.title.take(2),
                                            modifier = Modifier.align(Alignment.Center),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = pageSecondaryTextColor(),
                                        )
                                    }
                                }
                                Text(article.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                article.pubDate?.takeIf { it.isNotBlank() }?.let { published ->
                                    Text(published, style = MaterialTheme.typography.bodySmall, color = pageSecondaryTextColor(),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                        } else Column(Modifier.fillMaxWidth().clickable {
                            onArticleTapped(
                                article, article.origin, articles.toList(), selectedCategory,
                                viewModel.nextPageUrl, viewModel.page,
                            )
                        }) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                if (!article.image.isNullOrBlank()) {
                                    SourceVideoImage(article.image.orEmpty(), article.title, article.origin.ifBlank { sourceScope })
                                } else {
                                    Text(
                                        article.title.take(2),
                                        modifier = Modifier.align(Alignment.Center),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = pageSecondaryTextColor(),
                                    )
                                }
                                article.pubDate?.takeIf { it.isNotBlank() }?.let { published ->
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).fillMaxWidth()
                                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                                            .padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 5.dp),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Text(published, color = Color.White, style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Text(article.title, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        if (viewModel.error != null) {
                            RetryMessage("加载失败，请重试") {
                                if (viewModel.nextPageUrl.isNullOrBlank()) viewModel.retry()
                                else viewModel.loadNextPage()
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    viewModel: PyHomepageViewModel,
    bottomPaddingPx: Int,
    scrollToTopRequest: Int,
    scrollPositionCache: MutableMap<String, Int>,
    sourceScope: String,
    layout: DiscoverLayout,
    filtersExpandedByDefault: Boolean,
) {
    val homeData = viewModel.homeData
    val categories = listOf("推荐" to "") + homeData?.categories.orEmpty().map { it.name to it.id }
    val selected = categories.find { it.second == viewModel.selectedCategoryId }
    var categoriesCollapsed by remember(sourceScope, filtersExpandedByDefault) {
        mutableStateOf(!filtersExpandedByDefault)
    }
    val filterKey = viewModel.selectedFilters.toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" }
    val categoryKey = "home:$sourceScope:${viewModel.selectedCategoryId}:$filterKey"
    val videos = (viewModel.categoryData?.videos ?: homeData?.videos.orEmpty()).distinctBy { it.id }
    // 滚动状态按分类键创建：切换分类时拿到全新状态从顶部开始，避免沿用上一分类的滚动位置
    val gridState = remember(categoryKey) { LazyGridState() }
    val scrollHidden = rememberSecondaryCategoryHidden(gridState)
    val scope = rememberCoroutineScope()
    val showSecondaryBars = !categoriesCollapsed && !scrollHidden
    var paginationError by remember(viewModel.selectedSourceId, viewModel.selectedCategoryId, viewModel.selectedFilters) {
        mutableStateOf<String?>(null)
    }
    var showEmptyContent by remember(categoryKey) { mutableStateOf(false) }
    var retryRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(scrollToTopRequest) { gridState.scrollToItem(0) }
    LaunchedEffect(categoryKey, homeData, videos.size, viewModel.homeError) {
        showEmptyContent = false
        if (homeData != null && videos.isEmpty() && viewModel.homeError == null) {
            kotlinx.coroutines.delay(3000)
            showEmptyContent = true
        }
    }
    // 离开分类的瞬间网格会被重建，只有此刻还能读到旧分类的准确下标，因此在这里记录
    DisposableEffect(categoryKey) {
        onDispose {
            if (categoryKey.isNotEmpty()) {
                scrollPositionCache[categoryKey] = gridState.firstVisibleItemIndex
            }
        }
    }
    RestoreCategoryScroll(categoryKey.ifEmpty { null }, gridState, scrollPositionCache) {
        videos.size to viewModel.homeError
    }
    LaunchedEffect(viewModel, viewModel.selectedSourceId, viewModel.selectedCategoryId, viewModel.selectedFilters) {
        snapshotFlow {
            val count = viewModel.categoryData?.videos?.distinctBy { it.id }?.size ?: 0
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val shouldLoad = count > 0 && lastVisible >= (count - 6).coerceAtLeast(0) &&
                viewModel.selectedCategoryId.isNotEmpty() && viewModel.currentPage < viewModel.totalPages &&
                !viewModel.isLoadingMore && viewModel.homeError == null && paginationError == null
            Triple(shouldLoad, viewModel.currentPage, retryRequest)
        }.collect { (shouldLoad, page, _) ->
            if (shouldLoad) {
                viewModel.loadMorePage()
                snapshotFlow { viewModel.isLoadingMore }.first { !it }
                if (viewModel.currentPage == page) paginationError = "加载更多失败或该页暂无内容"
            }
        }
    }
    val retry: () -> Unit = {
        if (viewModel.selectedCategoryId.isEmpty()) viewModel.loadHome(viewModel.selectedSourceId)
        else viewModel.loadCategory(viewModel.selectedSourceId, viewModel.selectedCategoryId, viewModel.currentPage)
    }
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (categories.isNotEmpty()) {
                ModernTagBar(
                    items = categories.map { it.first },
                    selectedIndex = categories.indexOfFirst { it == selected },
                    onSelect = { index ->
                        val category = categories.getOrNull(index)
                        if (category != null && category.second == viewModel.selectedCategoryId) {
                            if (scrollHidden) {
                                scope.launch { gridState.animateScrollToItem(0) }
                            } else {
                                categoriesCollapsed = !categoriesCollapsed
                            }
                        } else {
                            categoriesCollapsed = false
                            category?.let { viewModel.selectCategory(it.second) }
                        }
                    },
                    verticalPadding = 0.dp,
                )
            }
            // 分类下辖细分类（py 插件 homeContent 返回的 filters），与首页 PyHomepageScreen 一致。
            // 选中「推荐」时不显示；切换到具体一级分类后，在下一栏展示对应筛选项。
            AnimatedVisibility(
                visible = showSecondaryBars,
                enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!categoriesCollapsed) {
                        homeData?.categories?.find { it.id == viewModel.selectedCategoryId }?.filters?.forEach { filter ->
                            if (filter.values.isNotEmpty()) {
                                val selectedValue = viewModel.selectedFilters[filter.key]
                                ModernTagBar(
                                    items = filter.values.map { it.name },
                                    selectedIndex = if (selectedValue == null) -1
                                    else filter.values.indexOfFirst { it.value == selectedValue },
                                    onSelect = { index ->
                                        filter.values.getOrNull(index)?.let {
                                            viewModel.selectFilter(filter.key, it.value)
                                        }
                                    },
                                    pickerTitle = filter.name.ifBlank { "选择${filter.key}" },
                                    verticalPadding = 0.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
        PullToRefreshBox(
            isRefreshing = viewModel.isRefreshing ||
                (homeData == null && videos.isEmpty() && viewModel.homeError == null),
            onRefresh = { viewModel.refreshCurrent() },
            modifier = Modifier.weight(1f),
        ) {
        when {
            videos.isEmpty() && viewModel.homeError != null -> EmptyBox("加载失败，请重试", retry)
            homeData == null && videos.isEmpty() -> Box(Modifier.fillMaxSize())
            videos.isEmpty() && showEmptyContent -> EmptyBox("该源暂无内容")
            videos.isEmpty() -> Box(Modifier.fillMaxSize())
            else -> {
                val bottomPadding = with(LocalDensity.current) { bottomPaddingPx.toDp() }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(layout.columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = layout.contentPadding(bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(layout.horizontalSpacing),
                    verticalArrangement = Arrangement.spacedBy(layout.resolvedVerticalSpacing()),
                ) {
                    items(videos, key = { it.id }) { video ->
                        if (layout == DiscoverLayout.LIST) {
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    viewModel.playVideoDirectly(viewModel.selectedSourceId, video.id, video.title)
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    Modifier.size(88.dp).clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    if (video.pic.isNotEmpty()) {
                                        SourceVideoImage(video.pic, video.title, viewModel.selectedSourceId)
                                    } else {
                                        Icon(AppIcons.OndemandVideo, null, Modifier.align(Alignment.Center), tint = pageSecondaryTextColor())
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(video.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Start)
                                    video.remarks.takeIf { it.isNotBlank() }?.let { remarks ->
                                        Text(remarks, style = MaterialTheme.typography.bodySmall, color = pageSecondaryTextColor(),
                                            modifier = Modifier.padding(top = 4.dp))
                                    }
                                }
                            }
                        } else if (layout == DiscoverLayout.CARDS) {
                            Column(Modifier.fillMaxWidth().clickable {
                                viewModel.playVideoDirectly(viewModel.selectedSourceId, video.id, video.title)
                            }) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    if (video.pic.isNotEmpty()) {
                                        SourceVideoImage(video.pic, video.title, viewModel.selectedSourceId)
                                    } else {
                                        Icon(AppIcons.OndemandVideo, null, Modifier.align(Alignment.Center), tint = pageSecondaryTextColor())
                                    }
                                }
                                Text(video.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        } else Column(Modifier.fillMaxWidth().clickable {
                            viewModel.playVideoDirectly(viewModel.selectedSourceId, video.id, video.title)
                        }) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                if (video.pic.isNotEmpty()) {
                                    SourceVideoImage(video.pic, video.title, viewModel.selectedSourceId)
                                } else {
                                    Icon(AppIcons.OndemandVideo, null, Modifier.align(Alignment.Center), tint = pageSecondaryTextColor())
                                }
                            }
                            Text(video.title, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp), minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        when {
                            paginationError != null -> RetryMessage(paginationError.orEmpty()) {
                                paginationError = null
                                retryRequest++
                            }
                            viewModel.homeError != null -> RetryMessage("加载失败，请重试", retry)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SourceVideoImage(url: String, title: String, sourceOrigin: String? = null) {
    // 传 sourceOrigin 让 OkHttpStreamFetcher 注入源请求头并执行 coverDecodeJs 图片解密，
    // 与经典订阅 RssArticlesAdapter / RssAdapter 的封面加载链路保持一致。
    AppImage(
        modifier = Modifier.fillMaxSize(),
        model = url,
        contentDescription = title,
        placeholderRes = R.drawable.image_rss_article,
        sourceOrigin = sourceOrigin,
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun RssStartHtmlContent(
    source: RssSource,
    html: String,
    userAgent: String?,
    cookie: String?,
    onClose: () -> Unit,
    pageUrl: String? = null,
    headers: Map<String, String> = emptyMap(),
    reloadKey: Int = 0,
    onPageStateChanged: (isHome: Boolean, pageUrl: String?, pageTitle: String?) -> Unit = { _, _, _ -> },
) {
    // 用稳定的整数版本控制 WebView 重建，避免每次 html/cookie 字符串变化都销毁重建导致白屏
    key(source.sourceUrl, reloadKey, pageUrl) {
        var webView by remember { mutableStateOf<WebView?>(null) }
        var isResumed by remember { mutableStateOf(false) }
        var isStartHtmlHome by remember(pageUrl) { mutableStateOf(pageUrl == null) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                isResumed = event == Lifecycle.Event.ON_RESUME
                if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) isResumed = false
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        val closePage: () -> Unit = {
            val current = webView
            // 停在 startHtml 首页时直接退出，避免 WebView 历史把系统返回吞掉，
            // 导致无法返回上一个源或首页。
            if (current?.canGoBack() == true && !isStartHtmlHome) {
                current.goBack()
            } else {
                onClose()
            }
        }
        BackHandler(enabled = isResumed, onBack = closePage)
        run {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    WebView(viewContext).apply {
                        webView = this
                        settings.javaScriptEnabled = source.enableJs || !pageUrl.isNullOrBlank()
                        settings.domStorageEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        userAgent?.let { settings.userAgentString = it }
                        settings.cacheMode = if (source.cacheFirst) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
                        addJavascriptInterface(WebCacheManager, nameCache)
                        val activity = findActivity(viewContext) as? androidx.appcompat.app.AppCompatActivity
                        val bridge = WebJsExtensions(source, activity, this)
                        val webCookieManager = CookieManager.getInstance()
                        var jsInjected = false
                        // 标记当前是否仍在展示 loadDataWithBaseURL 注入的 startHtml 主框架。
                        // 这类主框架已经由 processStartHtml() 处理（含 startJs/style/弹窗兼容 CSS），
                        // 不能再走 shouldInterceptRequest 的 OkHttp 重取，否则会被源站原始页覆盖成空白页。
                        var isStartHtmlDataPage = pageUrl == null
                        fun reportPageState(view: WebView?, url: String?) {
                            val historyIndex = view?.copyBackForwardList()?.currentIndex ?: 0
                            val atDataHome = pageUrl == null && historyIndex == 0 && (
                                url == null || url == source.sourceUrl ||
                                    url.startsWith("data:") || url.startsWith("about:")
                            )
                            // 从页面内跳转返回 startHtml 主框架时恢复标记，避免主框架被 OkHttp 重取覆盖成白板
                            if (atDataHome) isStartHtmlDataPage = true
                            val isHome = isStartHtmlDataPage || atDataHome
                            isStartHtmlHome = isHome
                            onPageStateChanged(isHome, if (isHome) null else url, view?.title)
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                handleUrlLoading(request.url)

                            @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
                            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                                handleUrlLoading(Uri.parse(url))

                            private fun handleUrlLoading(url: Uri): Boolean {
                                val overrideJs = source.shouldOverrideUrlLoading
                                if (!overrideJs.isNullOrBlank()) {
                                    val ruleResult = runCatching {
                                        runScriptWithContext(EmptyCoroutineContext) {
                                            source.evalJS(overrideJs) {
                                                put("java", bridge)
                                                put("url", url.toString())
                                            }.toString()
                                        }
                                    }.getOrNull()
                                    if (ruleResult.isTrue()) return true
                                }
                                return when (url.scheme?.lowercase()) {
                                    "http", "https" -> {
                                        // 真实页面跳转：之后的主框架才允许经 OkHttp 重取并注入 JS_URL
                                        isStartHtmlDataPage = false
                                        false
                                    }
                                    "legado", "yuedu" -> {
                                        runCatching {
                                            viewContext.startActivity(
                                                Intent(viewContext, OnLineImportActivity::class.java).apply { data = url }
                                            )
                                        }
                                        true
                                    }
                                    else -> {
                                        runCatching {
                                            androidx.appcompat.app.AlertDialog.Builder(viewContext)
                                                .setMessage(R.string.jump_to_another_app)
                                                .setPositiveButton(R.string.confirm) { _, _ ->
                                                    runCatching { viewContext.openUrl(url) }
                                                }
                                                .setNegativeButton("取消", null)
                                                .show()
                                        }
                                        true
                                    }
                                }
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                // 与经典订阅 ReadRssActivity 一致：每个页面都全局注入 basicJs，
                                // 否则 window.close() / screen.orientation.lock 在页面内跳转后失效。
                                view?.evaluateJavascript(basicJs, null)
                                reportPageState(view, url)
                            }

                            /**
                             * 与经典订阅 ReadRssActivity.CustomWebViewClient 对齐：
                             * 1. 拦截 nameUrl 返回 JS_INJECTION + preloadJs，保证 JS 桥可用；
                             * 2. 有 preloadJs 时主框架经 OkHttp 重新请求并注入 JS_URL / 同步 Cookie，
                             *    避免页面内跳转后桥丢失、Cookie 丢失导致的转圈或空白；
                             * 3. 执行源的 contentBlacklist / contentWhitelist。
                             */
                            override fun shouldInterceptRequest(
                                view: WebView, request: WebResourceRequest
                            ): WebResourceResponse? {
                                val url = request.url.toString()
                                if (request.isForMainFrame) {
                                    if (isStartHtmlDataPage) {
                                        // loadDataWithBaseURL 的主框架已带处理好的 startHtml，直接放行
                                        return super.shouldInterceptRequest(view, request)
                                    }
                                    if (!source.preloadJs.isNullOrBlank()) {
                                        jsInjected = false
                                        if (url.startsWith("data:text/html;") || request.method == "POST") {
                                            return super.shouldInterceptRequest(view, request)
                                        }
                                        return runBlocking(IO) {
                                            getModifiedContentWithJs(url, request, webCookieManager)
                                                ?: super.shouldInterceptRequest(view, request)
                                        }
                                    }
                                } else if (!jsInjected && url == nameUrl) {
                                    jsInjected = true
                                    return WebResourceResponse(
                                        "text/javascript",
                                        "utf-8",
                                        ByteArrayInputStream(
                                            "(() => {$JS_INJECTION\n${source.preloadJs.orEmpty()}\n})();".toByteArray()
                                        )
                                    )
                                }
                                val blacklist = source.contentBlacklist?.splitNotBlank(",")
                                if (!blacklist.isNullOrEmpty()) {
                                    blacklist.forEach { rule ->
                                        try {
                                            if (url.startsWith(rule) || url.matches(rule.toRegex())) {
                                                return createEmptyResource()
                                            }
                                        } catch (e: java.util.regex.PatternSyntaxException) {
                                            AppLog.put("黑名单规则正则语法错误 源名称:${source.sourceName} 正则:$rule", e)
                                        }
                                    }
                                } else {
                                    val whitelist = source.contentWhitelist?.splitNotBlank(",")
                                    if (!whitelist.isNullOrEmpty()) {
                                        whitelist.forEach { rule ->
                                            try {
                                                if (url.startsWith(rule) || url.matches(rule.toRegex())) {
                                                    return super.shouldInterceptRequest(view, request)
                                                }
                                            } catch (e: java.util.regex.PatternSyntaxException) {
                                                AppLog.put("白名单规则正则语法错误 源名称:${source.sourceName} 正则:$rule", e)
                                            }
                                        }
                                        return createEmptyResource()
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            private suspend fun getModifiedContentWithJs(
                                url: String,
                                request: WebResourceRequest,
                                cookieManager: CookieManager,
                            ): WebResourceResponse? {
                                try {
                                    val cookie = cookieManager.getCookie(url)
                                    // 补齐源 header（含 UA / Referer / 动态 JS 头）：
                                    // 之前只转发 WebView 的 requestHeaders，startHtml 页面内跳转会丢失源自定义头
                                    val mergedHeaders = LinkedHashMap<String, String>()
                                    headers.forEach { (key, value) ->
                                        if (!key.equals("Cookie", ignoreCase = true)) mergedHeaders[key] = value
                                    }
                                    request.requestHeaders?.forEach { (key, value) ->
                                        if (!key.equals("Cookie", ignoreCase = true)) mergedHeaders[key] = value
                                    }
                                    val res = okHttpClient.newCallResponse {
                                        url(url)
                                        method(request.method, null)
                                        if (!cookie.isNullOrEmpty()) addHeader("Cookie", cookie)
                                        mergedHeaders.forEach { (key, value) -> addHeader(key, value) }
                                    }
                                    res.headers("Set-Cookie").forEach { setCookie ->
                                        cookieManager.setCookie(url, setCookie)
                                    }
                                    val body = res.body
                                    val contentType = body.contentType()
                                    val mimeType = contentType?.toString()?.substringBefore(";") ?: "text/html"
                                    val charset = contentType?.charset() ?: Charsets.UTF_8
                                    val bodyText = body.text().let { originalText ->
                                        if (originalText.contains(nameUrl)) originalText
                                        else {
                                            val headStart = originalText.indexOf("<head", ignoreCase = true)
                                            if (headStart >= 0) {
                                                val closingHead = originalText.indexOf('>', startIndex = headStart)
                                                if (closingHead >= 0) {
                                                    StringBuilder(originalText).insert(closingHead + 1, JS_URL).toString()
                                                } else originalText
                                            } else originalText
                                        }
                                    }
                                    return WebResourceResponse(
                                        mimeType,
                                        charset.name(),
                                        ByteArrayInputStream(bodyText.toByteArray(charset))
                                    )
                                } catch (_: Exception) {
                                    return null
                                }
                            }

                            private fun createEmptyResource(): WebResourceResponse =
                                WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream("".toByteArray()))

                            override fun onPageFinished(view: WebView, url: String?) {
                                source.injectJs?.takeIf { it.isNotBlank() }?.let { view.evaluateJavascript(it, null) }
                                reportPageState(view, url)
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onCloseWindow(window: WebView?) = closePage()

                            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult): Boolean =
                                WebViewJsDialogHelper.alert(view, source.sourceName, message.orEmpty(), result)

                            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult): Boolean =
                                WebViewJsDialogHelper.confirm(view, source.sourceName, message.orEmpty(), result)

                            override fun onJsPrompt(view: WebView?, url: String?, message: String?, defaultValue: String?, result: android.webkit.JsPromptResult): Boolean =
                                WebViewJsDialogHelper.prompt(view, source.sourceName, message.orEmpty(), defaultValue, result)

                            override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                                if (source.showWebLog) {
                                    val messageLevel = consoleMessage.messageLevel().name
                                    val message = consoleMessage.message()
                                    AppLog.put("${source.getTag()}${messageLevel}: $message",
                                        NoStackTraceException("\n${message}\n- Line ${consoleMessage.lineNumber()} of ${consoleMessage.sourceId()}"))
                                    return true
                                }
                                return false
                            }
                        }
                        addJavascriptInterface(BasicRssBridge(this, closePage), nameBasic)
                        addJavascriptInterface(bridge, nameJava)
                        addJavascriptInterface(source, nameSource)
                        val view = this
                        val targetUrl = if (!pageUrl.isNullOrBlank()) pageUrl else source.sourceUrl
                        fun performLoad() {
                            if (webView !== view) return
                            if (!pageUrl.isNullOrBlank()) {
                                val loadHeaders = headers.toMutableMap()
                                if (userAgent != null) loadHeaders["User-Agent"] = userAgent
                                // 与经典订阅 ReadRssActivity 一致：带齐源 header（UA / Referer / 动态 JS 头）
                                if (loadHeaders.isEmpty()) view.loadUrl(pageUrl) else view.loadUrl(pageUrl, loadHeaders)
                            } else {
                                val baseUrl = if (source.loadWithBaseUrl) source.sourceUrl else null
                                view.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", source.sourceUrl)
                            }
                        }
                        // 与经典订阅 CookieManager.applyToWebView 一致：按目标页面基域应用 Cookie，
                        // 避免把 Cookie 绑死在 sourceUrl 导致目标域名收不到登录态。
                        // 使用 ViewModel 已按源 key 取到的 cookie，兼容 singleUrl 目标域名与源地址不同的情况。
                        val cookieBaseUrl = io.legado.app.utils.NetworkUtils.getBaseUrl(targetUrl)
                        // 同步写入 Cookie 后立即加载：异步回调可能在 WebView 被重组释放后才返回，
                        // 导致 performLoad 因 webView !== view 直接退出，页面停留在空白板。
                        if (cookieBaseUrl != null) {
                            cookie.orEmpty().split(';').map(String::trim).filter(String::isNotEmpty)
                                .forEach { webCookieManager.setCookie(cookieBaseUrl, it) }
                        }
                        webCookieManager.flush()
                        performLoad()
                    }
                },
                onRelease = {
                    if (webView === it) {
                        webView = null
                    }
                    it.releaseDiscoverWebView()
                },
            )
        }
    }
}

private fun findActivity(context: android.content.Context): android.app.Activity? = when (context) {
    is android.app.Activity -> context
    is android.content.ContextWrapper -> findActivity(context.baseContext)
    else -> null
}

private class BasicRssBridge(private val webView: WebView, private val onClose: () -> Unit) {

    @android.webkit.JavascriptInterface
    fun lockOrientation(@Suppress("UNUSED_PARAMETER") orientation: String) = Unit

    @android.webkit.JavascriptInterface
    fun onCloseRequested() {
        webView.post { onClose() }
    }
}

private fun WebView.releaseDiscoverWebView() {
    stopLoading()
    removeJavascriptInterface(nameCache)
    removeJavascriptInterface(nameBasic)
    removeJavascriptInterface(nameJava)
    removeJavascriptInterface(nameSource)
    webChromeClient = null
    webViewClient = WebViewClient()
    removeAllViews()
    destroy()
}

@Composable
private fun PageLoadingIndicator() {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp))
    }
}

@Composable
private fun RetryMessage(text: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = pageSecondaryTextColor(), textAlign = TextAlign.Center)
        TextButton(onClick = onRetry) { Text("重试") }
    }
}

@Composable
private fun LoadingBox(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text(text, style = MaterialTheme.typography.bodyMedium, color = pageSecondaryTextColor(), modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun EmptyBox(text: String, onRetry: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (onRetry == null) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = pageSecondaryTextColor(), textAlign = TextAlign.Center)
        } else {
            RetryMessage(text, onRetry)
        }
    }
}
