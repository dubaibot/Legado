package io.legado.app.ui.main.discovery

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.constant.BookType
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.book.isNotShelf
import io.legado.app.lib.dialogs.alert
import io.legado.app.utils.GSON
import io.legado.app.utils.StringUtils
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.normalizeFileName
import io.legado.app.utils.sendToClip
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.search.SearchContentType
import androidx.activity.result.contract.ActivityResultContracts
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.association.SourceConfirmImportDialog
import io.legado.app.ui.association.confirmPyImports
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.file.LocalSourceImport
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.main.homepage.PyHomepageViewModel
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.main.rss.RssSourceLauncher
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 统一发现页 Fragment。
 *
 * 作为底部导航「发现」Tab 的容器，使用 ComposeView 承载 [DiscoverScreen]。
 * 顶栏（首页源式）与发现内容在此接线：
 * - 搜索跳转 [SearchActivity]、历史跳转 [DiscoverHistoryActivity]、设置跳转源管理
 * - 书源与订阅源在发现页显示分类和内容、首页源切换并展示首页内容
 */
class DiscoverFragment() : Fragment(), MainFragmentInterface {

    /** 发现页 ViewModel，绑定到 Activity 作用域，避免 Tab 切换时数据重载 */
    private val discoverViewModel: DiscoverViewModel by activityViewModels()

    /** 首页源 ViewModel，与首页 Tab 共享，复用首页源数据加载与播放能力 */
    private val pyViewModel: PyHomepageViewModel by activityViewModels()
    private val bookViewModel: DiscoverBookViewModel by activityViewModels()
    private val rssViewModel: DiscoverRssViewModel by activityViewModels()

    /**
     * 分类浏览位置记录缓存（分类键 -> 首个可见条目下标）。
     *
     * 仅当前源发现有效：切源由 DiscoverScreen 清空，切走本页（Tab 切换）在此清空。
     * 视图在离屏缓存中组合不销毁，必须显式清理。
     */
    private val scrollPositionCache = mutableMapOf<String, Int>()
    private var suppressRssPreload by mutableStateOf(false)

    override fun setUserVisibleHint(isVisibleToUser: Boolean) {
        super.setUserVisibleHint(isVisibleToUser)
        if (!isVisibleToUser) scrollPositionCache.clear()
    }

    private val importDoc = registerForActivityResult(HandleFileContract()) { result ->
        val uris = (result.uris + listOfNotNull(result.uri)).distinct()
        if (uris.isEmpty()) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val prepared = LocalSourceImport.prepareUris(requireContext(), uris)
            if (prepared.contents.isNotEmpty()) {
                showDialogFragment(
                    SourceConfirmImportDialog(
                        contents = prepared.contents,
                        onImported = { _, _, name, count ->
                            Toast.makeText(
                                requireContext(),
                                "已导入「$name」（$count 项）",
                                Toast.LENGTH_LONG,
                            ).show()
                            discoverViewModel.refresh()
                            pyViewModel.refreshSources()
                        },
                        onClosed = {
                            if (prepared.pendingPyUris.isNotEmpty()) {
                                confirmPyImports(prepared.pendingPyUris) {
                                    discoverViewModel.refresh()
                                    pyViewModel.refreshSources()
                                }
                            }
                        },
                    )
                )
            } else if (prepared.pendingPyUris.isNotEmpty()) {
                confirmPyImports(prepared.pendingPyUris) {
                    discoverViewModel.refresh()
                    pyViewModel.refreshSources()
                }
            } else {
                Toast.makeText(
                    requireContext(),
                    if (prepared.failedCount > 0) {
                        "导入失败：${prepared.failedCount} 个文件无法识别"
                    } else {
                        "未选择有效文件"
                    },
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private var lastExportIsRss: Boolean = false

    private val exportSourceResult = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            alert(R.string.export_success) {
                val url = uri.toString()
                if (url.isAbsUrl()) {
                    setMessage(DirectLinkUpload.getSummary())
                    val time = System.currentTimeMillis()
                    shibboleth {
                        val shibbolethType = if (lastExportIsRss) StringUtils.RSS_SOURCE else StringUtils.BOOK_SOURCE
                        val shibbolethUrl = StringUtils.toShibboleth(url, shibbolethType, time)
                        alert(R.string.shibboleth) {
                            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                                editView.setText(shibbolethUrl)
                            }
                            customView { alertBinding.root }
                            okButton {
                                requireContext().sendToClip(shibbolethUrl)
                            }
                        }
                    }
                }
                val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(url)
                }
                customView { alertBinding.root }
                okButton {
                    requireContext().sendToClip(url)
                }
            }
        }
    }

    private fun exportSource(source: DiscoverSourceItem) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val exportData = withContext(IO) {
                when (source.type) {
                    DiscoverSourceType.BOOK -> {
                        val book = appDb.bookSourceDao.getBookSource(source.url) ?: return@withContext null
                        lastExportIsRss = false
                        val name = "bookSource_${book.bookSourceName.normalizeFileName()}.json"
                        val file = File(context.filesDir, "shareBookSource.json")
                        file.writeText(GSON.toJson(listOf(book)))
                        HandleFileContract.FileData(name, file, "application/json")
                    }
                    DiscoverSourceType.RSS -> {
                        val rss = appDb.rssSourceDao.getByKey(source.url) ?: return@withContext null
                        lastExportIsRss = true
                        val name = "rssSource_${rss.sourceName.normalizeFileName()}.json"
                        val file = File(context.filesDir, "shareRssSource.json")
                        file.writeText(GSON.toJson(listOf(rss)))
                        HandleFileContract.FileData(name, file, "application/json")
                    }
                    else -> null
                }
            }
            if (exportData == null) {
                Toast.makeText(requireContext(), "导出失败", Toast.LENGTH_SHORT).show()
                return@launch
            }
            exportSourceResult.launch {
                mode = HandleFileContract.EXPORT
                fileData = exportData
            }
        }
    }

    private var editingSource: DiscoverSourceItem? = null
    private val sourceEditLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val source = editingSource ?: return@registerForActivityResult
        editingSource = null
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val newUrl = result.data?.getStringExtra("origin")?.takeIf { it.isNotBlank() } ?: source.url
            discoverViewModel.selectSource("${source.type.name}:$newUrl")
        }
    }

    private val rssLauncher: ActivityResultLauncher<Intent> = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        when {
            data.getBooleanExtra("backToHomePage", false) -> {
                (activity as? MainActivity)?.switchToHomePage()
            }
            !data.getStringExtra("switchRssUrl").isNullOrBlank() -> {
                val url = data.getStringExtra("switchRssUrl")!!
                suppressRssPreload = true
                discoverViewModel.selectSource("RSS:$url")
                RssSourceLauncher.openByUrl(
                    requireContext(), viewLifecycleOwner.lifecycleScope,
                    url, rssLauncher,
                    fromDiscover = true,
                )
            }
            !data.getStringExtra("switchSourceKey").isNullOrBlank() -> {
                discoverViewModel.selectSource(data.getStringExtra("switchSourceKey")!!)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        suppressRssPreload = false
        discoverViewModel.refresh()
        pyViewModel.refreshSources()
        updateStartHtmlNavigation()
    }

    override fun onPause() {
        (activity as? MainActivity)?.setMainBottomNavigationVisible(true)
        super.onPause()
    }

    private fun updateStartHtmlNavigation() {
        val source = discoverViewModel.currentSource.value
        (activity as? MainActivity)?.setMainBottomNavigationVisible(
            source?.type != DiscoverSourceType.RSS || source.startHtml.isNullOrBlank(),
        )
    }

    /** 底栏占用的底部高度（px），由 MainActivity 通知更新 */
    private var bottomPaddingPx by mutableIntStateOf(0)
    private var scrollToTopRequest by mutableIntStateOf(0)

    constructor(position: Int) : this() {
        val bundle = Bundle()
        bundle.putInt("position", position)
        arguments = bundle
    }

    override val position: Int? get() = arguments?.getInt("position")

    override fun updateMainBottomPadding(bottomPadding: Int) {
        bottomPaddingPx = bottomPadding
    }

    /** 底栏重复选中时通知 Compose 内容回到顶部 */
    fun scrollToTop() {
        scrollToTopRequest++
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        bottomPaddingPx = (activity as? MainActivity)?.mainContentBottomPadding() ?: 0
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                LegadoTheme {
                    DiscoverScreen(
                        viewModel = discoverViewModel,
                        bookViewModel = bookViewModel,
                        rssViewModel = rssViewModel,
                        pyViewModel = pyViewModel,
                        bottomPaddingPx = bottomPaddingPx,
                        scrollToTopRequest = scrollToTopRequest,
                        scrollPositionCache = scrollPositionCache,
                        suppressRssPreload = suppressRssPreload,
                        onSearchRequested = {
                            val source = discoverViewModel.currentSource.value
                            val type = source?.pickerType?.let { SearchContentType.valueOf(it) }
                                ?: SearchContentType.BOOK
                            SearchActivity.start(
                                requireContext(), null,
                                searchScope = source?.takeIf { it.type == DiscoverSourceType.BOOK }
                                    ?.let { "${it.name.replace(":", "")}::${it.url}" },
                                searchType = type,
                                sourceKey = source?.let {
                                    if (it.type == DiscoverSourceType.HOME) it.key else it.id
                                },
                                requestFocusOnStart = true,
                            )
                        },
                        onSettingsRequested = {
                            startActivity<SourceManageActivity>()
                        },
                        onEditRequested = { source ->
                            when (source.type) {
                                DiscoverSourceType.BOOK -> {
                                    editingSource = source
                                    sourceEditLauncher.launch(android.content.Intent(requireContext(), BookSourceEditActivity::class.java).apply {
                                        putExtra("sourceUrl", source.url)
                                    })
                                }
                                DiscoverSourceType.RSS -> {
                                    editingSource = source
                                    sourceEditLauncher.launch(android.content.Intent(requireContext(), RssSourceEditActivity::class.java).apply {
                                        putExtra("sourceUrl", source.url)
                                    })
                                }
                                DiscoverSourceType.HOME -> Unit
                            }
                        },
                        onImportRequested = {
                            importDoc.launch {
                                mode = HandleFileContract.FILE
                                allowExtensions = LocalSourceImport.allowExtensions
                                multiple = true
                            }
                        },
                        onLocalImportRequested = {
                            importDoc.launch {
                                mode = HandleFileContract.FILE
                                allowExtensions = LocalSourceImport.allowExtensions
                                multiple = true
                            }
                        },
                        onNetworkImportRequested = { type, url ->
                            (activity as? MainActivity)?.openImportUi(type, url)
                        },
                        onExportSourceRequested = { source ->
                            exportSource(source)
                        },
                        onStartHtmlVisibilityChanged = { visible ->
                            (activity as? MainActivity)?.setMainBottomNavigationVisible(!visible)
                            if (visible) bottomPaddingPx = 0
                            else bottomPaddingPx = (activity as? MainActivity)?.mainContentBottomPadding() ?: 0
                        },
                        onLoginRequested = { source ->
                            startActivity<SourceLoginActivity> {
                                putExtra(
                                    "type",
                                    if (source.type == DiscoverSourceType.BOOK) "bookSource" else "rssSource"
                                )
                                putExtra("key", source.url)
                            }
                        },
                        onHomeSourceTapped = { source ->
                            pyViewModel.selectSource(source.id)
                        },
                        onRssSourceTapped = { item ->
                            suppressRssPreload = true
                            discoverViewModel.selectSource(item.key)
                            RssSourceLauncher.openByUrl(
                                requireContext(),
                                viewLifecycleOwner.lifecycleScope,
                                item.url,
                                rssLauncher,
                                fromDiscover = true,
                            )
                        },
                        onBookTapped = { book ->
                            if (book.type and BookType.video > 0) {
                                viewLifecycleOwner.lifecycleScope.launch {
                                    val inBookshelf = withContext(IO) {
                                        appDb.bookDao.getBook(book.bookUrl)?.isNotShelf == false
                                    }
                                    startActivity<VideoPlayerActivity> {
                                        putExtra("bookUrl", book.bookUrl)
                                        putExtra("inBookshelf", inBookshelf)
                                        putExtra(PreferKey.layoutModeOverride, 1)
                                    }
                                }
                            } else {
                                startActivity<BookInfoActivity> {
                                    putExtra("name", book.name)
                                    putExtra("author", book.author)
                                    putExtra("bookUrl", book.bookUrl)
                                }
                            }
                        },
                        onArticleTapped = { article, origin, articles, category, nextPageUrl, page ->
                            viewLifecycleOwner.lifecycleScope.launch {
                                val source = withContext(IO) { appDb.rssSourceDao.getByKey(origin) }
                                ReadRss.readRss(
                                    this@DiscoverFragment, article, source, articles,
                                    category?.first, category?.second ?: source?.sourceUrl,
                                    nextPageUrl, page,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

}
