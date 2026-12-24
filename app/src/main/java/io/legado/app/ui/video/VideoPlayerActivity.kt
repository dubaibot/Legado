package io.legado.app.ui.video

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Menu
import android.view.WindowManager
import android.view.textclassifier.TextClassifier
import android.widget.PopupMenu
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.viewpager2.widget.ViewPager2
import androidx.recyclerview.widget.GridLayoutManager
import androidx.core.widget.NestedScrollView
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.google.android.flexbox.FlexboxLayoutManager
import com.google.android.flexbox.FlexWrap
import com.shuyu.gsyvideoplayer.listener.GSYSampleCallBack
import com.shuyu.gsyvideoplayer.video.StandardGSYVideoPlayer
import com.shuyu.gsyvideoplayer.video.base.GSYVideoView
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookSourceType
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.data.PlayHistoryStore
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssEpisode
import io.legado.app.data.entities.RssRoute
import io.legado.app.data.entities.RssSource
import io.legado.app.data.video.PlayLine
import io.legado.app.data.video.VideoItem
import io.legado.app.data.video.VideoSource
import io.legado.app.data.video.VideoSourceRegistry
import io.legado.app.databinding.ActivityVideoPlayerBinding
import io.legado.app.help.GlideImageGetter
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.WebCacheManager
import io.legado.app.help.book.addType
import io.legado.app.help.book.isNotShelf
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.model.webBook.WebBook
import io.legado.app.help.player.PlaybackErrorPolicy
// add-dlna-cast：DLNA/UPnP 投屏（菜单入口 + 本地播放器控制通道 + 会话状态）
import io.legado.app.help.dlna.CastPhase
import io.legado.app.help.dlna.DlnaCastManager
import io.legado.app.help.dlna.PlayerControl
import io.legado.app.help.exoplayer.FirstFramePreloader
import io.legado.app.help.exoplayer.PngStripDataSourceFactory
import io.legado.app.help.gsyVideo.VideoPlayer
import io.legado.app.help.player.ErrorMapper
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.SilentSslWebViewClient
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.getInjectionString
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebViewPool
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.model.VideoPlay
import io.legado.app.model.VideoPlaybackQueue
import io.legado.app.help.video.VideoPlaylistHolder
import io.legado.app.service.VideoPlayService
import io.legado.app.service.DlnaCastService
import io.legado.app.ui.video.cast.DlnaCastDialog
import io.legado.app.ui.widget.compose.AppUiTokens
import io.legado.app.ui.widget.compose.showComposeConfirmDialog
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.model.SourceCallBack
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.favorites.RssFavoritesDialog
import io.legado.app.ui.rss.search.ChangeRssArticleSourceDialog
import io.legado.app.ui.rss.search.RssSearchSourceHolder
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.video.config.SettingsDialog
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppDropdownMenu
import io.legado.app.ui.widget.components.GlassTopAppBar
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.text.ScrollTextView
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.dpToPx
import io.legado.app.utils.gone
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.invisible
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.openUrl
import io.legado.app.utils.postEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setHtml
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.utils.visible
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class VideoPlayerActivity : VMBaseActivity<ActivityVideoPlayerBinding, VideoPlayerViewModel>(),
    SettingsDialog.CallBack, RssFavoritesDialog.Callback, VideoSettingsPanel.SettingsPanelCallback {

    companion object {
        const val EXTRA_PREPARE_BOOK_INFO = "prepareBookInfo"
        const val EXTRA_RESTORE_FULLSCREEN = "restoreFullscreen"
    }

    private var pendingRestoreFullscreen = false
    private var restoringFloatingPlayer = false

    override val binding by viewBinding(ActivityVideoPlayerBinding::inflate)
    override val viewModel by viewModels<VideoPlayerViewModel>()

    // 主题架构 v2：沉浸播放页不随主题事件重建（避免打断播放），Compose 侧经 ThemeSync 刷新
    override val recreateOnThemeChange: Boolean
        get() = false
    // P0-1: playerView 从 legacyContainer 获取（legacyContainer 已隐藏但 XML 保留避免编译错误）
    // ViewPager2 模式下使用 currentFragment?.playerView，此字段仅供 Legacy 代码路径引用
    private val playerView: VideoPlayer by lazy { binding.playerView }

    // video-player-redesign：播放器覆盖按钮/更多菜单状态
    private var composeTitle = ""
    private var starChecked = false
    private var starVisible = false
    private var showCustomBtn = false
    private var showRefresh = false
    private var showLogin = false
    private var showChangeSource = false

    // video-player-redesign：合并播放页 Tab 状态
    private var currentTab = 0  // 0=简介 1=推荐 2=换源
    private var recommendLoaded = false
    private var sourceSwitchLoaded = false
    private var sourceSwitchJob: Job? = null

    // R3 沉浸竖滑风格：ViewPager2 相关
    // video-player-dual-layout D1：初值由持久化 layoutMode 决定（0=沉浸式 ViewPager，1=传统 legacy）
    private var useViewPagerMode = VideoPlay.layoutMode == 0
    /**
     * 会话级布局模式覆盖（video-merged-detail-play）：
     * -1=未传（按持久化 layoutMode 偏好），0=强制沉浸，1=强制合并（传统布局）
     * 由入口 intent `layout_mode_override` 传入，仅作用于本次会话，不污染持久化偏好；
     * 用户经设置面板主动切换时清空覆盖并写持久化。
     */
    private var layoutModeOverride: Int = -1
    private var sourceDetail: io.legado.app.data.video.VideoDetail? = null
    private var episodesReversed = false
    private var videoPagerAdapter: VideoPagerAdapter? = null
    private var currentFragment: VideoFragment? = null
    internal var settingsPanel: VideoSettingsPanel? = null  // 阶段5：当前打开的设置面板引用
    // P0-1.4: 视频播放错误对话框引用（防止重复弹窗）
    private var errorDialog: AlertDialog? = null
    private var initIntroView = false
    private val introTextView by lazy {
        initIntroView = true
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.view_book_intro, binding.tvIntroContainer, false) as ScrollTextView
        view.setTypeface(view.typeface, android.graphics.Typeface.NORMAL)
        view.paint.isFakeBoldText = false
        view.maxLines = Int.MAX_VALUE
        view.ellipsize = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            view.revealOnFocusHint = false
        }
        view
    }
    private var pooledWebView: PooledWebView? = null
    private val imgAvailableWidth by lazy {
        val textView = introTextView
        textView.width - textView.paddingLeft - textView.paddingRight - 8.dpToPx()
    }
    private var initGetter = false
    private val glideImageGetter by lazy {
        initGetter = true
        GlideImageGetter(
            this,
            introTextView,
            lifecycle,
            imgAvailableWidth,
            VideoPlay.source?.getKey()
        )
    }

    private val textViewTagHandler by lazy {
        TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
            override fun onButtonClick(name: String, click: String) {
                viewModel.onButtonClick(this@VideoPlayerActivity, "info button $name" , click)
            }
        })
    }
    private var isNew = true
    internal var isFullScreen = false
    private var fullscreenHost: VideoPlayer? = null
    private var fullscreenFragment: VideoFragment? = null
    private var fullscreenExitInProgress = false
    private var pagerInputBeforeFullscreen = false
    private var orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    /**
     * singleTask 复用：ViewPager2 页面切换回调引用（onNewIntent 重置时需 unregister，防止重复注册）
     */
    private var pageChangeCallback: ViewPager2.OnPageChangeCallback? = null

    // video-playlist-continuity：快速滑动防错乱——滑动中只记录落点页，停稳（IDLE）后统一处理
    private var vpScrollState: Int = ViewPager2.SCROLL_STATE_IDLE
    private var pendingPosition: Int = -1

    /** initView 幂等守卫：onNewIntent 重初始化时避免重复注册 ViewModel 观察者 */
    private var isViewInitialized = false

    /** video-player-redesign：入口绑定期间禁止选集自动滚动（进入播放页不自动滚到底部） */
    private var isEntryBinding = false

    /**
     * T2.8: initSource 协程 Job 引用（onPause 时取消，解决 Bug-25：onPause 后 initSource 仍运行导致资源泄漏）
     */
    private var initSourceJob: Job? = null

    /**
     * AD-04: 播放历史定时保存 Job（每10s保存一次，onPause取消）
     */
    private var historySaveJob: Job? = null

    /**
     * AD-04: 获取当前文章URL（用于PlayHistory复合主键）
     * 订阅源模式返回当前文章link，单URL模式返回空字符串
     */
    private fun getCurrentArticleUrl(): String {
        return VideoPlay.rssArticles?.getOrNull(VideoPlay.rssArticleIndex)?.link ?: ""
    }

    /**
     * AD-04: 保存当前播放进度到PlayHistoryStore
     * 失败不影响主播放链路（PlayHistoryStore内部runCatching包裹）
     * video-player-dual-layout AD-05：switchLayoutMode 场景支持 force+positionOverride
     * （切换窗口绕过互斥标记强制落库精确位置，供恢复链使用）
     */
    private fun savePlayHistory(force: Boolean = false, positionOverride: Long = -1L) {
        // AD-06：切换窗口短路——旧片进度不得写入新影片历史键（historyKeyUrl 已随 initSource 变更）
        // video-player-dual-layout AD-05：布局切换重建窗口同样短路
        if (!force && (VideoPlay.switchingInProgress || VideoPlay.layoutSwitchInProgress)) return
        // 4.8b（Z9）：键改用 historyKeyUrl（嗅探前原始 URL，源侧 token 轮换后仍可重嗅）；
        // rssSourceId 填充真实订阅源 ID（原恒空串）
        val videoUrl = VideoPlay.historyKeyUrl ?: return
        if (videoUrl.isBlank()) return
        val position = if (positionOverride > 0) positionOverride else VideoPlay.videoManager.currentPosition
        val duration = VideoPlay.videoManager.duration
        if (position <= 0) return
        PlayHistoryStore.save(
            articleUrl = getCurrentArticleUrl(),
            videoUrl = videoUrl,
            position = position,
            duration = duration,
            rssSourceId = (VideoPlay.source as? RssSource)?.sourceUrl ?: ""
        )
    }

    /**
     * AD-04: 恢复播放进度（initSource成功后调用）
     * 异步加载PlayHistory，若position>10s则延迟2s后seekTo+Toast提示
     * 失败不影响主播放链路
     */
    private fun restorePlayHistory() {
        // 4.8b（Z9）：恢复键与保存键一致（嗅探前原始 URL）
        val videoUrl = VideoPlay.historyKeyUrl ?: return
        if (videoUrl.isBlank()) return
        // 直播流不恢复进度（直播是实时的）
        if (videoUrl.contains("m3u8")) {
            VideoPlay.probeLiveStream(videoUrl)
        }
        val articleUrl = getCurrentArticleUrl()
        lifecycleScope.launch {
            if (videoUrl.contains("m3u8") && VideoPlay.isLiveStreamAwait(videoUrl)) {
                return@launch
            }
            val history = PlayHistoryStore.load(articleUrl, videoUrl)
            if (history != null && history.position > 10_000) {
                // 延迟2s给ExoPlayer prepare时间
                delay(2_000)
                withContext(Main) {
                    try {
                        val player = playerView.getCurrentPlayer()
                        player.seekTo(history.position)
                        val minutes = history.position / 60_000
                        val seconds = (history.position % 60_000) / 1_000
                        toastOnUi(String.format(getString(R.string.player_history_resume), minutes, seconds))
                        AppLog.put("PlayHistoryStore: resume to ${history.position}ms")
                    } catch (e: Exception) {
                        AppLog.put("PlayHistoryStore: resume failed, error=${e.javaClass.simpleName}")
                    }
                }
            }
        }
    }

    /**
     * T1.13 方案B: VideoPlay 状态快照（解决 Bug-14 + Bug-24 + Bug-6：8 实例快速切换状态串扰）
     *
     * 思路：onActivityCreated 时保存 VideoPlay 单例的关键状态快照到 Activity 字段，
     * 后续此 Activity 内部优先使用快照字段，避免被其他 Activity 实例修改 VideoPlay 单例后状态串扰。
     *
     * 注：本方案为"状态快照"（方案B），保留 VideoPlay object 单例不变，风险最低。
     * 后续如需彻底解决，可升级为方案A（改为 class，每个 Activity 持有独立实例）。
     */
    private var snapshotVideoUrl: String? = null
    private var snapshotVideoTitle: String? = null
    private var snapshotSingleUrl: Boolean = false
    private var snapshotInBookshelf: Boolean = true
    private val bookSourceEditResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource {
                    showCustomBtn = (VideoPlay.source as? BookSource)?.customButton == true
                }
            }
        }
    private val rssSourceEditResult =
        registerForActivityResult(StartActivityContract(RssSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource()
            }
        }
    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            if (it[2] as Boolean) {
                VideoPlay.chapterInVolumeIndex = it[0] as Int
                val durChapterPos = it[1] as Int
                VideoPlay.durVolumeIndex = it[3] as Int
                VideoPlay.chapterInVolumeIndex = it[4] as Int
                VideoPlay.upEpisodes()
                VideoPlay.saveRead(durChapterPos)
                if (VideoPlay.episodes.isNullOrEmpty()) {
                    binding.chapters.visibility = View.GONE
                } else {
                    binding.chapters.visibility = View.VISIBLE
                    showToc(VideoPlay.episodes!!)
                }
                upView()
                VideoPlay.startPlay(playerView)
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        initPlayerOverlay()
        initFromIntent(intent)
        onBackPressedDispatcher.addCallback(this) {
            if (isFullScreen) {
                toggleFullScreen()
                return@addCallback
            }
            finish()
        }
    }

    /**
     * singleTask 复用：旧播放会话 Teardown + 按新 Intent 重建会话
     *
     * 根因（用户2026-08-26反馈）：VideoPlayerActivity 为 singleTask 启动模式，
     * 已存在实例时新 Intent 走 onNewIntent，若不复用处理，新播放请求被静默忽略，
     * VideoPlay 单例残留上一次播放状态（如下载视频的 videoUrl/singleUrl），
     * 导致"下载管理播放完下载视频后，再从订阅源在线播放"仍播放旧视频，
     * 破坏内置播放器的订阅源嗅探播放功能。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        exitFullScreen()
        setIntent(intent)
        val newIntent = intent
        val isNewPlayRequest = intent.getBooleanExtra("isNew", true)
        if (!isNewPlayRequest) {
            pendingRestoreFullscreen = intent.getBooleanExtra(EXTRA_RESTORE_FULLSCREEN, false)
            restoringFloatingPlayer = true
            (VideoPlay.videoManager.listener() as? io.legado.app.help.gsyVideo.FloatingPlayer)?.let {
                VideoPlay.savePlayState(it)
                it.needDestroy = false
            }
            VideoPlay.isResumeFromFloat = true
            val requestedLayoutMode = intent.getIntExtra(PreferKey.layoutModeOverride, -1)
                .takeIf { it in 0..1 }
            val switchedToImmersive = requestedLayoutMode == 0 && !useViewPagerMode
            if (requestedLayoutMode == 0) {
                layoutModeOverride = 0
                if (switchedToImmersive) {
                    switchLayoutMode(0, persistPreference = false)
                    currentFragment?.playerView?.post {
                        if (!isFinishing && !isDestroyed) {
                            completeFloatingPlayerRestore()
                        }
                    }
                }
            }
            if (!switchedToImmersive) {
                if (useViewPagerMode) {
                    currentFragment?.deactivatePlayer()
                    currentFragment?.activatePlayer()
                    currentFragment?.playerView?.post {
                        if (!isFinishing && !isDestroyed) {
                            completeFloatingPlayerRestore()
                        }
                    }
                } else {
                    startLegacyPlayback()
                }
            }
            return
        }
        pendingRestoreFullscreen = false
        restoringFloatingPlayer = false
        AppLog.put("VideoPlayerActivity onNewIntent: singleTask 收到新播放意图, reset old session")
        // 1. 取消进行中的 initSource 协程
        if (initSourceJob?.isActive == true) {
            initSourceJob?.cancel()
            AppLog.put("VideoPlayerActivity onNewIntent: old initSourceJob cancelled")
        }
        // 2. 释放旧会话播放器（video-player-dual-layout D4：按当前布局模式拆卸，防 GSY 全屏窗口残留）
        if (useViewPagerMode) {
            currentFragment?.deactivatePlayer()
            currentFragment?.releasePlayer()
            currentFragment = null
            pageChangeCallback?.let { binding.viewPager.unregisterOnPageChangeCallback(it) }
            pageChangeCallback = null
            binding.viewPager.adapter = null
            videoPagerAdapter = null
            // 显式 FragmentTransaction API（不依赖 fragment-ktx 的顶层扩展）
            supportFragmentManager.beginTransaction().apply {
                supportFragmentManager.fragments.filterIsInstance<VideoFragment>()
                    .forEach { remove(it) }
                commitAllowingStateLoss()
            }
            supportFragmentManager.executePendingTransactions()
        } else {
            runCatching { playerView.getCurrentPlayer().release() }
        }
        // 3. 重置 VideoPlay 单会话状态（订阅源文章列表上下文由 ReadRss 在 startActivity 前写入）
        // 仅当新意图的 record 命中当前 VideoPlay.rssArticles 列表时才保留文章场景上下文；
        // 否则（如历史记录单篇播放：同传 sourceKey+record 却不带文章列表）清空，
        // 防止上一会话残留列表导致 ViewPager2 文章模式数据错配
        val rssRecord = newIntent.getStringExtra("record")
        val rssList = VideoPlay.rssArticles
        val isRssArticleIntent = !rssList.isNullOrEmpty() && !rssRecord.isNullOrBlank() &&
            rssList.any { it.link == rssRecord }
        VideoPlay.resetForNewIntent(preserveRssArticlesContext = isRssArticleIntent)
        // 新播放会话：推荐/换源 Tab 缓存同步失效，避免展示上一部影片的数据
        recommendLoaded = false
        resetSourceSwitchState()
        // 4. 重新走初始化流程（与首次启动一致）
        initPlayerOverlay()
        initFromIntent(newIntent)
    }

    /**
     * 按 Intent 初始化播放会话（onActivityCreated 与 onNewIntent 共用）
     */
    private fun initFromIntent(intent: Intent) {
        isNew = intent.getBooleanExtra("isNew", true)
        restoringFloatingPlayer = !isNew
        pendingRestoreFullscreen = !isNew && intent.getBooleanExtra(EXTRA_RESTORE_FULLSCREEN, false)
        // video-merged-detail-play：会话级布局模式覆盖（0=沉浸，1=合并），非法值按未传
        layoutModeOverride = intent.getIntExtra(PreferKey.layoutModeOverride, -1).takeIf { it in 0..1 } ?: -1
        // Size and reveal the merged page before source initialization can suspend.
        useViewPagerMode = (layoutModeOverride.takeIf { it in 0..1 } ?: VideoPlay.layoutMode) == 0
        binding.legacyContainer.visibility = if (useViewPagerMode) View.GONE else View.VISIBLE
        binding.viewPagerContainer.visibility = if (useViewPagerMode) View.VISIBLE else View.GONE
        if (!useViewPagerMode) {
            setupPlayerView()
            binding.tabBar.visible()
            binding.contentFrame.visible()
            binding.data.visible()
            if (isNew) {
                bindLegacyMetadata(intent.getStringExtra("videoTitle"))
                sourceDetail = null
                episodesReversed = false
                binding.chaptersContainer.gone()
                binding.volumes.gone()
                binding.chapters.gone()
                binding.tvIntroContainer.removeAllViews()
                playerView.findViewById<View>(R.id.start)?.gone()
            }
        }
        if (isNew) {
            externalShelfBook = null
            intent.getStringExtra("videoUrl")?.let {
                VideoPlay.videoUrl = it
                VideoPlay.singleUrl = true
            } ?: run {
                // 修复（用户2026-08-26 真机日志铁证）：新播放请求未带 videoUrl（订阅源/书源嗅探场景）时，
                // 若上一会话残留单URL状态（如下载管理播放完下载视频后 Activity 销毁退出，VideoPlay 单例
                // 未清理 singleUrl=true + videoUrl=file://），startPlay 会误进 singleUrl 分支播放旧下载视频。
                // 此处清残留，让 startPlay 走 source（RssSource/BookSource）嗅探分支播放新内容。
                if (VideoPlay.singleUrl || VideoPlay.videoUrl != null) {
                    AppLog.put("VideoPlayerActivity initFromIntent: clear stale singleUrl state, singleUrl=${VideoPlay.singleUrl}, videoUrl=${VideoPlay.videoUrl?.take(2)}")
                    VideoPlay.singleUrl = false
                    VideoPlay.videoUrl = null
                }
            }
            intent.getStringExtra("videoTitle")?.let {
                VideoPlay.videoTitle = it
                // LogVar 弹幕检索用片名：选集后 videoTitle 会被覆写为集名，此处留存原片名
                VideoPlay.showTitle = it
            }
            // py 源集数列表：解析 episodesJson 设置 rssEpisodes + pyEpisodesPluginId
            // 注意：VideoPlay.initSource() 会重置 rssEpisodes/rssEpisodeIndex（多线路状态重建），
            // 此处仅解析暂存，initSource 返回后再回填，避免选集列表被清空
            val episodeJson = intent.getStringExtra("episodesJson")
            val initialEpisodeIndexExtra = intent.getIntExtra("initialEpisodeIndex", 0)
            val pyPluginIdExtra = intent.getStringExtra("pyPluginId")
            val pyVideoItemIdExtra = intent.getStringExtra("pyVideoItemId")
            if (isNew && !pyPluginIdExtra.isNullOrBlank() && !pyVideoItemIdExtra.isNullOrBlank()) {
                VideoPlay.videoSkipSeriesIdentity = "plugin:$pyPluginIdExtra:$pyVideoItemIdExtra"
            }
            var intentEpisodes: List<RssEpisode>? = null
            var intentEpisodeIndex = 0
            var intentPyPluginId: String? = null
            episodeJson?.let { json ->
                try {
                    val arr = org.json.JSONArray(json)
                    val episodes = (0 until arr.length()).mapNotNull { i ->
                        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                        RssEpisode(
                            title = obj.optString("title"),
                            url = obj.optString("url"),
                            duration = 0L,
                            cover = "",
                            flag = obj.optString("flag"),
                        )
                    }
                    if (episodes.isNotEmpty()) {
                        intentEpisodes = episodes
                        intentEpisodeIndex = intent.getIntExtra("initialEpisodeIndex", 0).coerceIn(0, episodes.size - 1)
                        pyPluginIdExtra?.let { intentPyPluginId = it }
                        AppLog.put("initFromIntent: episodes parsed, size=${episodes.size}, idx=$intentEpisodeIndex, pyPlugin=${intentPyPluginId?.take(2)}")
                    }
                } catch (e: Exception) {
                    AppLog.put("initFromIntent: parse episodesJson failed", e)
                }
            }
            val sourceKey = intent.getStringExtra("sourceKey")
            val sourceType = intent.getIntExtra("sourceType", 0)
            val bookUrl = intent.getStringExtra("bookUrl")
            val record = intent.getStringExtra("record")
            // P0-7：真实书架身份改由 VideoPlay.initSource 按**库中 notShelf 位**解析
            // （resolveVideoBookshelfState），此处只给结构性缺省：
            // - 无 bookUrl（纯 URL 直连/下载播放）没有书籍身份 ⇒ 恒「已入架」，退出不弹加入书架
            // - 有 bookUrl ⇒ 先取传入值，随后的 initSource 会用库中身份纠正（旧行为恒 true 会误判临时书）
            VideoPlay.inBookshelf = if (bookUrl.isNullOrBlank()) {
                true
            } else {
                intent.getBooleanExtra("inBookshelf", true)
            }
            // T1.13 方案B: 保存 VideoPlay 状态快照到 Activity 字段（解决 8 实例快速切换状态串扰）
            snapshotVideoUrl = VideoPlay.videoUrl
            snapshotVideoTitle = VideoPlay.videoTitle
            snapshotSingleUrl = VideoPlay.singleUrl
            snapshotInBookshelf = VideoPlay.inBookshelf
            AppLog.put("VideoPlayerActivity state snapshot saved: singleUrl=$snapshotSingleUrl, inBookshelf=$snapshotInBookshelf")
            // py 源后台解析路径：未传 videoUrl 但传了 pyVideoItemId，标记 singleUrl 避免 initSource 因 source==null 失败
            if (pyVideoItemIdExtra != null && VideoPlay.videoUrl.isNullOrBlank()) {
                VideoPlay.singleUrl = true
            }
            // T2.8: 保存 initSource 协程 Job 引用，onPause 时取消
            initSourceJob = lifecycleScope.launch {
                if (!bookUrl.isNullOrBlank()) {
                    val stored = withContext(IO) { io.legado.app.data.appDb.bookDao.getBook(bookUrl) }
                    val externalSource = stored?.getVariable("videoSourceId")
                    if (!externalSource.isNullOrBlank()) {
                        intent.removeExtra("bookUrl")
                        intent.putExtra("pyPluginId", externalSource)
                        intent.putExtra("pyVideoItemId", stored.getVariable("videoItemId"))
                        intent.putExtra("videoTitle", stored.name)
                        initFromIntent(intent)
                        return@launch
                    }
                }
                if (!VideoPlay.initSource(sourceKey, sourceType, bookUrl, record)) {
                    // V-004-P0-2: initSource 失败记录日志（VideoPlay.initSource 内部已记录详细原因）
                    // 根因：004 日志 18:48-19:16 期间 9 次 Activity 启动但播放器未初始化，原 finish() 无日志
                    AppLog.put("VideoPlayerActivity initSource failed, finish activity, sourceKey=${sourceKey?.take(2)}***")
                    finish()
                    return@launch
                }
                // py 源后台解析：pyVideoItemId 存在时，detail()+play() 取播放地址与集数列表
                pyVideoItemIdExtra?.let { itemId ->
                    pyPluginIdExtra?.let { pluginId ->
                        try {
                            val info = VideoSourceRegistry.getSourceInfo(pluginId) ?: return@let
                            val source = VideoSourceRegistry.createSource(info) ?: return@let
                            val detail = source.detail(itemId)
                            sourceDetail = detail
                            VideoPlay.videoDescription = detail.desc
                            if (!useViewPagerMode) showRssLegacyInfo()
                            val playLines = detail.playLines
                            if (playLines.isNotEmpty()) {
                                val firstLine = playLines.first()
                                val result = source.play(firstLine.url, firstLine.flag)
                                val resolvedUrl = result.url.ifBlank { firstLine.url }
                                VideoPlay.videoUrl = resolvedUrl
                                VideoPlay.singleUrl = true
                                // 按 flag（线路名）归组，保留多清晰度线路结构；线路 Tab 依赖 rssRoutes
                                val routes = groupPyPlayLines(playLines)
                                VideoPlay.rssRoutes = routes
                                VideoPlay.rssRouteIndex = 0
                                VideoPlay.rssEpisodes = routes.firstOrNull()?.episodes ?: emptyList()
                                VideoPlay.rssEpisodeIndex = 0
                                VideoPlay.pyEpisodesPluginId = pluginId
                                AppLog.put(
                                    "initSourceJob: py source resolved, routes=${routes.size}, " +
                                        "episodes=${VideoPlay.rssEpisodes?.size}, url=${resolvedUrl.take(40)}"
                                )
                            }
                        } catch (e: Exception) {
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            AppLog.put("initSourceJob: py source resolve failed: $itemId", e)
                        }
                    }
                }
                // initSource 会重置 rssEpisodes/rssEpisodeIndex（多线路状态重建），
                // 此处回填 intent 传入的 py 源集数列表，保证首页/订阅源播放器选集列表不丢失
                intentEpisodes?.let { episodes ->
                    VideoPlay.rssEpisodes = episodes
                    VideoPlay.rssEpisodeIndex = intentEpisodeIndex
                    intentPyPluginId?.let { VideoPlay.pyEpisodesPluginId = it }
                }
                // P0-1: 统一 ViewPager2 模式（video-player-dual-layout D2 起按持久化 layoutMode 分发：沉浸式走 ViewPager2，传统布局走 legacyContainer）
                // 书源/单URL模式：单 Fragment + 禁用滑动
                // 订阅源模式：多 Fragment + 垂直滑动
                // startPlay 由首个 Fragment 的 activatePlayer() 触发
                // video-player-dual-layout D2：新会话按持久化 layoutMode 分发（沉浸式/传统布局）
                if (canShelfExternalVideo()) {
                    val plugin = intent.getStringExtra("pyPluginId")!!
                    val item = intent.getStringExtra("pyVideoItemId")!!
                    externalShelfBook = withContext(IO) {
                        io.legado.app.data.appDb.bookDao.getBook(
                            "video-source:" + android.net.Uri.encode(plugin) + ":" + android.net.Uri.encode(item)
                        )
                    }
                }
                dispatchLayoutMode()
                initView()
                // py 源集数列表：触发 UI 显示集数选择器
                if (VideoPlay.rssEpisodes.isNullOrEmpty().not()) {
                    postEvent(EventBus.UP_VIDEO_INFO, arrayListOf(1))
                }
                upStarMenu()
                restorePlayHistory()
                VideoPlay.prefetchNextNeighbor()
            }
        } else {
            // 非新建恢复：从悬浮窗返回，按 layoutMode 分发布局（D3）
            (VideoPlay.videoManager.listener() as? io.legado.app.help.gsyVideo.FloatingPlayer)?.let {
                VideoPlay.savePlayState(it)
                it.needDestroy = false
            }
            VideoPlay.isResumeFromFloat = true
            // T1.13 方案B: 恢复场景也保存状态快照
            snapshotVideoUrl = VideoPlay.videoUrl
            snapshotVideoTitle = VideoPlay.videoTitle
            snapshotSingleUrl = VideoPlay.singleUrl
            snapshotInBookshelf = VideoPlay.inBookshelf
            // video-player-dual-layout D3：悬浮窗恢复按 layoutMode 分发，布局不漂移（R10）
            dispatchLayoutMode()
            initView()
        }
    }

    /**
     * T2.8: onPause 取消 initSource 协程（解决 Bug-25：onPause 后 initSource 仍运行导致资源泄漏）
     *
     * 场景：用户快速切 Activity 时，initSource 协程可能在 onPause 后仍在运行（如等待网络请求），
     * 导致资源泄漏 + 状态污染。onPause 时主动取消。
     */
    /**
     * add-dlna-cast AD-14：向投屏会话暴露**本地播放器控制通道**。
     *
     * 故意不缓存播放器引用：每次调用都经 [currentFragment] 现取句柄，
     * 这样布局切换/Activity 重建后不会指向已销毁的旧实例（避免内存泄漏与空指针）。
     * 全程 runCatching —— 通道是"尽力而为"，失败不该影响投屏主流程。
     */
    private val castPlayerControl = object : PlayerControl {
        override fun pauseLocal() {
            // 本通道由 DlnaCastManager 在 IO 线程调用，而 ExoPlayer 要求主线程访问：
            // 直接调用会抛 "Player is accessed on the wrong thread"（异常被内层吞掉后
            // 本地实际未暂停 → 手机与电视双路播放；2026-09-16 真机日志实证）
            runOnUiThread {
                kotlin.runCatching { currentFragment?.playerView?.currentPlayer?.onVideoPause() }
            }
        }

        override fun resumeLocal() {
            runOnUiThread {
                kotlin.runCatching { currentFragment?.playerView?.currentPlayer?.onVideoResume() }
            }
        }

        override fun currentPositionMs(): Long =
            kotlin.runCatching { VideoPlay.videoManager.currentPosition }.getOrDefault(0L)
    }

    override fun onPause() {
        super.onPause()
        // add-dlna-cast AD-14：Activity 离开前台即注销通道，防止单例持有 Activity
        DlnaCastManager.playerControl = null
        if (initSourceJob?.isActive == true) {
            initSourceJob?.cancel()
            AppLog.put("VideoPlayerActivity onPause: initSourceJob cancelled")
        }
        // AD-04: 取消定时保存 + 保存最后一次播放进度
        historySaveJob?.cancel()
        savePlayHistory()
        // A3 修复：onPause 延迟清理预加载缓存（30s 后清理，避免快速切回时缓存失效）
        FirstFramePreloader.delayedClearCache()
    }

    /**
     * A3 修复：onResume 取消延迟清理（保留预加载缓存）
     *
     * 场景：用户快速切回时取消延迟清理，缓存命中首帧秒开。
     */
    override fun onResume() {
        super.onResume()
        FirstFramePreloader.cancelDelayedClear()
        // add-dlna-cast：注册本地播放器控制通道（与 onPause 的注销成对）
        DlnaCastManager.playerControl = castPlayerControl
        // AD-05 兜底：通知曾被系统清理时重建，保证"会话在跑就一定能看到入口"
        if (DlnaCastManager.isCastingActive()) {
            DlnaCastService.start(this)
        }
        // AD-04: 启动定时保存播放进度（每10s）
        historySaveJob = lifecycleScope.launch {
            while (true) {
                delay(10_000)
                savePlayHistory()
            }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        restoreFullscreenIfReady()
    }

    private fun completeFloatingPlayerRestore() {
        if (!restoringFloatingPlayer || VideoPlay.isResumeFromFloat) return
        restoringFloatingPlayer = false
        // The destination owns the surface/listener before the overlay is released.
        stopService(Intent(this, VideoPlayService::class.java))
        restoreFullscreenIfReady()
    }

    private fun restoreFullscreenIfReady() {
        if (!pendingRestoreFullscreen || restoringFloatingPlayer ||
            !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return
        val activePlayer = if (useViewPagerMode) currentFragment?.playerView else playerView
        activePlayer ?: return
        activePlayer.post {
            if (!pendingRestoreFullscreen || restoringFloatingPlayer || isFinishing || isDestroyed ||
                !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return@post
            // Consume before rotating; onPrepared is optional when cloning a prepared player.
            pendingRestoreFullscreen = false
            intent.removeExtra(EXTRA_RESTORE_FULLSCREEN)
            if (!isFullScreen) toggleFullScreen()
        }
    }

    // 修复：重写 onSupportNavigateUp，Toolbar 返回箭头委托给 onBackPressedDispatcher
    // 之前未重写此方法，点击左上角返回箭头时调用默认 NavUtils.navigateUpFromSameTask，
    // 该方法依赖 AndroidManifest 中 PARENT_ACTIVITY 声明，未声明时返回按钮无响应。
    // 现委托给 onBackPressedDispatcher，与系统返回键行为一致（全屏退出全屏，非全屏 finish）
    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    // ==================== R3 沉浸竖滑风格：ViewPager2 模式管理 ====================

    /**
     * R3 沉浸竖滑风格：切换到 ViewPager2 沉浸式模式
     *
     * 隐藏旧模式布局，显示 ViewPager2 容器。
     * 订阅源非单URL时在 initSource 后调用。
     * 首个 Fragment 的播放由 onFragmentViewReady → activatePlayer 触发。
     */
    private fun switchToViewPagerMode() {
        useViewPagerMode = true
        binding.legacyContainer.gone()
        binding.viewPagerContainer.visible()

        // video-player-redesign：顶栏已移除，返回按钮由播放器覆盖按钮直接委托 onBackPressedDispatcher。
        updateSourceDependentMenu()

        // P0-1: 书源/单URL模式禁用滑动（单 Fragment），订阅源模式保持垂直滑动
        // video-booksource-align-rss AD-01：书源视频单页化——恒 1 页禁滑，集数/线路切换仅经
        // 选择器与详情抽屉；上滑=列表下一影片由手势层驱动（onBookVerticalFling → switchToBookFromList）
        val isSinglePage = VideoPlay.singleUrl || VideoPlay.book != null

        // 配置 ViewPager2
        videoPagerAdapter = VideoPagerAdapter(this)
        binding.viewPager.apply {
            orientation = ViewPager2.ORIENTATION_VERTICAL
            offscreenPageLimit = 1
            // 书源/单URL模式禁用滑动
            isUserInputEnabled = !isSinglePage
            adapter = videoPagerAdapter
            pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
                override fun onPageScrollStateChanged(state: Int) {
                    super.onPageScrollStateChanged(state)
                    vpScrollState = state
                    // 快速滑动防错乱核心：停稳后才统一处理落点页（写索引/标题/触发切换）
                    if (state == ViewPager2.SCROLL_STATE_IDLE && pendingPosition != -1) {
                        val pos = pendingPosition
                        pendingPosition = -1
                        handlePageSelected(pos)
                    }
                }

                override fun onPageSelected(position: Int) {
                    super.onPageSelected(position)
                    // 滑动中（DRAGGING/SETTLING）只记录落点，不写索引不改标题，防止快速滑动时中间页污染状态
                    if (vpScrollState != ViewPager2.SCROLL_STATE_IDLE) {
                        pendingPosition = position
                        return
                    }
                    handlePageSelected(position)
                }
            }
            registerOnPageChangeCallback(pageChangeCallback!!)
        }

        // 文章列表模式：定位到用户点击的文章索引（非0时需设置）
        // 索引钳制：rssArticles 可能被替换为更短列表而 rssArticleIndex 未同步复位，
        // 直接 setCurrentItem 越界会触发预取帧校验崩溃（IndexOutOfBoundsException）
        VideoPlay.rssArticles?.takeIf { it.isNotEmpty() }?.let { articles ->
            if (VideoPlay.rssArticleIndex > 0) {
                val target = VideoPlay.rssArticleIndex.coerceAtMost(articles.size - 1)
                binding.viewPager.setCurrentItem(target, false)
            }
        }
        // video-booksource-align-rss AD-01：书源单页恒 0，历史集数定位由
        // startPlay 内 chapterInVolumeIndex 章节解析承担，无需 ViewPager 定位

        // 设置标题
        composeTitle = VideoPlay.videoTitle ?: ""
    }

    // ==================== video-player-dual-layout：布局分发与传统布局 ====================

    /**
     * D1/D2/D3 统一分发入口：按持久化 layoutMode 挂载对应容器（AD-01 四分发点路由）
     */
    private fun dispatchLayoutMode() {
        // video-merged-detail-play：会话级覆盖优先于持久化偏好（列表直达等场景强制合并布局）
        val targetMode = layoutModeOverride.takeIf { it in 0..1 } ?: VideoPlay.layoutMode
        if (targetMode == 1) {
            setupLegacyMode()
        } else {
            switchToViewPagerMode()
        }
    }

    /**
     * 传统布局挂载（K1-K7 骨架复活）：
     * 顶栏已在根布局共用（AD-10）；播放器槽位本就在 legacyContainer（无实例迁移）；
     * setupPlayerView 复活接线（16:9/全屏按钮/返回监听/onPrepared 校准）；
     * 起播由 startLegacyPlayback 显式触发（K3，不依赖 Fragment.activatePlayer）；
     * 信息区经 bindLegacyInfo 双源绑定（K7）。
     */
    private fun setupLegacyMode() {
        useViewPagerMode = false
        binding.viewPagerContainer.gone()
        binding.legacyContainer.visible()
        updateSourceDependentMenu()
        setupPlayerView()
        bindLegacyExtras()
        bindLegacyInfo()
        composeTitle = VideoPlay.videoTitle ?: ""
        startLegacyPlayback()
    }

    /**
     * video-player-redesign：传统布局辅助绑定。
     * 收藏、下载与悬浮窗入口位于 Tab 栏。
     * 此处仅保留 DLNA 投屏状态条绑定。
     */
    private fun bindLegacyExtras() {
        // add-dlna-cast AD-05 兜底②：投屏中状态条 —— 面板被关/通知被清后用户仍能看到并回到面板
        lifecycleScope.launch {
            DlnaCastManager.state.collect { st ->
                if (st.phase == CastPhase.CASTING) {
                    binding.dlnaCastBanner.text =
                        getString(R.string.dlna_casting_banner, st.currentDevice?.friendlyName ?: "")
                    binding.dlnaCastBanner.visible()
                } else {
                    binding.dlnaCastBanner.gone()
                }
            }
        }
        binding.dlnaCastBanner.setOnClickListener { openCastPanel() }
    }

    /** W2-B2：打开设置面板（镜像 VideoFragment.showSettingsPanel 的 Activity 版） */
    private fun showLegacySettingsPanel() {
        val panel = VideoSettingsPanel.newInstance()
        panel.playerView = playerView
        panel.callback = this
        settingsPanel = panel
        panel.show(supportFragmentManager, VideoSettingsPanel.TAG)
    }

    /** Synchronize detail and fullscreen shelf actions. */
    private fun upLegacyStarState() {
        val isFavorite = isPlayerFavorite()
        binding.btnFavorite.isSelected = isFavorite
        binding.btnFavorite.setText(
            if (isFavorite) R.string.already_in_bookshelf else R.string.nb_file_add_shelf
        )
        binding.btnFavorite.visibility =
            if (VideoPlay.book != null || canShelfExternalVideo() || VideoPlay.canFavoriteCurrent()) View.VISIBLE else View.INVISIBLE
        playerView.getCurrentPlayer().refreshPlayerFavoriteState()
        currentFragment?.playerView?.getCurrentPlayer()?.refreshPlayerFavoriteState()
    }

    /**
     * K3 传统布局起播：镜像 VideoFragment.activatePlayer 的分支逻辑
     * （悬浮窗恢复走 clonePlayState 链；书源/文章/集数三分支与沉浸式一致）
     */
    private fun startLegacyPlayback() {
        val pv = playerView.getCurrentPlayer()
        if (VideoPlay.isResumeFromFloat) {
            // D3：悬浮窗恢复——clonePlayState 链与 VideoPlayService 同构（R10）
            VideoPlay.isResumeFromFloat = false
            VideoPlay.clonePlayState(pv)
            pv.setSurfaceToPlay()
            pv.startAfterPrepared()
            completeFloatingPlayerRestore()
        } else {
            when {
                VideoPlay.book != null -> VideoPlay.startPlay(pv)
                !VideoPlay.rssArticles.isNullOrEmpty() ->
                    VideoPlay.switchToArticle(VideoPlay.rssArticleIndex, pv)
                else -> {
                    val episode = VideoPlay.rssEpisodes?.getOrNull(VideoPlay.rssEpisodeIndex)
                    if (episode != null) {
                        VideoPlay.playRssEpisode(pv, episode)
                    } else {
                        VideoPlay.startPlay(pv)
                    }
                }
            }
        }
    }

    /**
     * K7 传统布局信息区双源绑定：书源分支复用现有渲染链（showCover/showBook/showToc/showVolumes），
     * 订阅源分支由 UP_VIDEO_INFO legacy 分支接管（showRssRoutes/showRssEpisodes）；
     * 缺失区块优雅隐藏；「下一部」入口仅书源列表队列场景可见（R5）。
     * 注：rssEpisode.cover/duration 为预留字段（当前恒空），封面回退 rssArticle.image、时长隐藏。
     */
    private fun bindLegacyInfo() {
        isEntryBinding = true
        // video-source-dual-track AD-04：线路/集数列表已并入 legacy_scroll 整体滚动（wrap_content），
        // 关闭其自身嵌套滚动，避免与外层 NestedScrollView 争抢手势。
        // 注意：该属性只能在视图构造完成后于运行时设置——若写在 XML 的 android:nestedScrollingEnabled 上，
        // 会在 View.<init> 阶段回调 setNestedScrollingEnabled()，而 NestedScrollView/RecyclerView 的
        // NestedScrollingChildHelper 此时尚未创建，直接抛 NPE（2026-09-18 真机崩溃实证）。
        binding.volumes.isNestedScrollingEnabled = false
        binding.chapters.isNestedScrollingEnabled = false
        val book = VideoPlay.book
        // W3 诊断日志：确认分支走向与数据状态（图片/按钮问题定位）
        AppLog.put("bindLegacyInfo: book=${if (book != null) book.name.take(4) else "null"}, routes=${VideoPlay.rssRoutes?.size}, episodes=${VideoPlay.rssEpisodes?.size}, articles=${VideoPlay.rssArticles?.size}, articleIdx=${VideoPlay.rssArticleIndex}, articleImg=${VideoPlay.rssArticles?.getOrNull(VideoPlay.rssArticleIndex)?.image?.isNotBlank()}")
        when {
            book != null -> {
                binding.data.visible()
                showBook(book)
                val volumes = VideoPlay.volumes
                if (volumes.isNotEmpty()) {
                    binding.chaptersContainer.visible()
                    showVolumes(volumes)
                } else {
                    binding.volumes.gone()
                    binding.tvRouteLabel.gone()
                }
                if (!VideoPlay.episodes.isNullOrEmpty()) {
                    binding.chaptersContainer.visible()
                    binding.chapters.visible()
                    showToc(VideoPlay.episodes!!)
                } else {
                    binding.chapters.gone()
                    binding.tvEpisodeLabel.gone()
                }
                upNextFilmVisible()
            }
            VideoPlay.source is RssSource || sourceDetail != null ||
                !VideoPlay.rssArticles.isNullOrEmpty() || !VideoPlay.rssRoutes.isNullOrEmpty() ||
                !VideoPlay.rssEpisodes.isNullOrEmpty() -> {
                // 订阅源：封面/简介为文章或集数据（rssArticle.image 回退 rssEpisode.cover 预留字段）
                binding.data.visible()
                showRssLegacyInfo()
                binding.chaptersContainer.visible()
                val routes = VideoPlay.rssRoutes
                if (!routes.isNullOrEmpty() && routes.size > 1) {
                    showRssRoutes(routes)
                } else {
                    binding.volumes.gone()
                    binding.tvRouteLabel.gone()
                    val episodes = VideoPlay.rssEpisodes
                    if (!episodes.isNullOrEmpty()) {
                        binding.chapters.visible()
                        showRssEpisodes(episodes)
                    } else {
                        binding.chapters.gone()
                        binding.tvEpisodeLabel.gone()
                    }
                }
                upNextFilmVisible()
            }
            else -> {
                // 单 URL 无详情时仍保留信息行占位。
                binding.data.visible()
                bindLegacyMetadata(VideoPlay.videoTitle)
                binding.tvRouteLabel.gone()
                binding.tvEpisodeLabel.gone()
                upNextFilmVisible()
            }
        }
        isEntryBinding = false
    }

    /**
     * 把 py 源的扁平 PlayLine 按 flag（线路名，空则回退 name 的「·」前缀）归组为多线路。
     * 每组一条 RssRoute，集数 title 去掉线路名前缀；flag 透传给 RssEpisode，切线路/选集经 play(url, flag) 解析。
     */
    private fun groupPyPlayLines(lines: List<PlayLine>): List<RssRoute> {
        if (lines.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, MutableList<RssEpisode>>()
        lines.forEachIndexed { index, line ->
            val routeName = line.flag.takeIf { it.isNotBlank() }
                ?: line.name.substringBefore("·").takeIf { it.isNotBlank() && it != line.name }
                ?: "线路${index + 1}"
            val title = line.name.substringAfter("·", line.name).ifBlank { line.name }
            grouped.getOrPut(routeName) { mutableListOf() }.add(
                RssEpisode(
                    title = title,
                    url = line.url,
                    duration = 0L,
                    cover = "",
                    flag = line.flag,
                )
            )
        }
        return grouped.map { (name, episodes) -> RssRoute(name = name, episodes = episodes) }
    }

    /** 从文本中解析视频元数据（导演、演员、年份、地区、类型等） */
    private data class VideoMeta(
        val director: String? = null,
        val actor: String? = null,
        val year: String? = null,
        val region: String? = null,
        val genre: String? = null
    )

    private fun bindLegacyMetadata(title: String?, latest: String? = null, meta: VideoMeta = VideoMeta()) {
        val unknown = getString(R.string.unknown)
        binding.run {
            tvSourceTag.gone()
            tvSite.gone()
            tvOther.gone()
            tvAuthor.gone()
            tvName.visible()
            tvName.text = title?.takeIf { it.isNotBlank() } ?: unknown
            tvRemark.visible()
            tvRemark.text = getString(R.string.lasted_show, latest?.takeIf { it.isNotBlank() } ?: unknown)
            val director = meta.director?.takeIf { it.isNotBlank() }
            if (director != null) {
                tvDirector.visible()
                tvDirector.text = getString(R.string.video_director_label, director)
            } else {
                tvDirector.gone()
            }
            val actor = meta.actor?.takeIf { it.isNotBlank() }
            if (actor != null) {
                tvActor.visible()
                tvActor.text = getString(R.string.video_actor_label, actor)
            } else {
                tvActor.gone()
            }
        }
    }

    private fun parseVideoMeta(
        text: String?,
        preferredDirector: String? = null,
        preferredActor: String? = null,
    ): VideoMeta {
        // 结构化字段（源直接提供）优先，desc 正则只做兜底
        val preferred = VideoMeta(
            director = preferredDirector?.takeIf { it.isNotBlank() },
            actor = preferredActor?.takeIf { it.isNotBlank() },
        )
        if (text.isNullOrBlank()) return preferred
        val plain = text.replace(Regex("(?i)<br\\s*/?>|</p>|</div>"), "\n")
            .replace(Regex("<[^>]*>"), " ").trim()
        fun extract(pattern: Regex): String? {
            val match = pattern.find(plain)
            return match?.groupValues?.get(1)?.takeIf { it.isNotBlank() }?.trim()
        }
        return VideoMeta(
            director = preferred.director
                ?: extract(Regex("导演[：:]\\s*(.+?)(?=\\s*(?:演员|主演|年份|年代|地区|类型|简介)[：:]|[\\r\\n；;]|$)")),
            actor = preferred.actor
                ?: extract(Regex("(?:演员|主演)[：:]\\s*(.+?)(?=\\s*(?:导演|年份|年代|地区|类型|简介)[：:]|[\\r\\n；;]|$)")),
            year = extract(Regex("(?:年份|年代)[：:]\\s*(\\d{4})")),
            region = extract(Regex("(?:地区|区域)[：:]\\s*([^，,、。；;]+)")),
            genre = extract(Regex("(?:类型|分类)[：:]\\s*([^，,、。；;]+)"))
        )
    }

    /**
     * K7 订阅源信息区绑定（W2-B4 用户反馈⑤：列表信息自动对接，零新增字段）
     * - 名称：源详情、文章标题、会话片名依次兜底
     * - 最新：原始集列表最后一集标题，回退详情元数据
     * - 简介：rssArticle.description ←（兜底）content 去 HTML 标签纯文本
     * - 封面：rssArticle.image ←（兜底）rssEpisode.cover[预留字段恒空] → 默认图
     */
    private fun showRssLegacyInfo() {
        // W3（用户反馈④）：article 兜底链补全——集数模式（rssArticles 空）接 rssStar/rssRecord.toRssArticle()，
        //   封面/简介从阅读记录/收藏实体带过来，不再空白
        val article = VideoPlay.rssArticles?.getOrNull(VideoPlay.rssArticleIndex)
            ?: VideoPlay.rssStar?.toRssArticle()
            ?: VideoPlay.rssRecord?.toRssArticle()
        binding.data.visible()
        val title = sourceDetail?.title?.takeIf { it.isNotBlank() }
            ?: article?.title?.takeIf { it.isNotBlank() }
            ?: VideoPlay.showTitle?.takeIf { it.isNotBlank() } ?: VideoPlay.videoTitle
        // 解析视频元数据：从 description/content 中提取导演、演员、年份、地区、类型
        val metaText = article?.description?.takeIf { it.isNotBlank() }
            ?: sourceDetail?.desc?.takeIf { it.isNotBlank() }
            ?: VideoPlay.videoDescription?.takeIf { it.isNotBlank() }
            ?: article?.content?.takeIf { it.isNotBlank() }
        val meta = parseVideoMeta(metaText, sourceDetail?.director, sourceDetail?.actor)
        val latest = VideoPlay.rssEpisodes?.lastOrNull()?.title?.takeIf { it.isNotBlank() }
            ?: VideoPlay.rssRoutes?.getOrNull(VideoPlay.rssRouteIndex)?.episodes
                ?.lastOrNull()?.title?.takeIf { it.isNotBlank() }
            ?: metaText?.let {
                Regex("(?:最新|更新至|状态|备注)[：:]\\s*([^<\\n\\r]+)").find(it)?.groupValues?.get(1)?.trim()
            }
        bindLegacyMetadata(title, latest, meta)
        // 简介：description → content 去标签兜底（订阅源常无 description）
        val rawIntro = article?.description?.takeIf { it.isNotBlank() }
            ?: sourceDetail?.desc?.takeIf { it.isNotBlank() }
            ?: VideoPlay.videoDescription?.takeIf { it.isNotBlank() }
            ?: article?.content?.takeIf { it.isNotBlank() }?.let { html ->
                Regex("<[^>]*>").replace(html, " ").replace(Regex("\\s+"), " ").trim()
            }
        if (!rawIntro.isNullOrBlank()) {
            showPlainIntro(rawIntro)
        } else {
            // 无简介：清空容器，隐藏占位
            binding.tvIntroContainer.removeAllViews()
        }
        // 封面：article.image → rssEpisode.cover（预留字段恒空，保留兜底链）
        val coverUrl = sourceDetail?.pic?.takeIf { it.isNotBlank() } ?: article?.image
            ?: VideoPlay.rssEpisodes?.getOrNull(VideoPlay.rssEpisodeIndex)?.cover
        binding.ivCover.visible()
        if (!coverUrl.isNullOrBlank()) {
            binding.ivCover.load(coverUrl)
        }
        // coverUrl 空时保留 XML 默认占位图
    }

    /** W2-B4：纯文本简介渲染（无 usehtml/useweb 特性，直接 TextView 展示） */
    private fun showPlainIntro(text: String) {
        if (introTextView.parent !== binding.tvIntroContainer || pooledWebView != null) {
            destroyWeb()
            binding.tvIntroContainer.removeAllViews()
            binding.tvIntroContainer.addView(introTextView)
        }
        introTextView.text = text
    }

    /**
     * 播放页内即时切换布局（AD-05 六步时序契约）：
     * 1 直读当前位置 → 2 互斥标记短路 saveRead/定时保存 → 3 主线程串行释放旧容器 →
     * 4 新容器 setUp → 5 PlayHistoryStore 权威恢复（双恢复点去重）→ 6 清标记
     *
     * @return true = 实际执行了切换；false = 目标模式与当前一致，未做任何事
     *（供 F182 过渡反馈判断是否要亮提示，避免同模式点击也闪一条提示）
     */
    internal fun switchLayoutMode(targetMode: Int, persistPreference: Boolean = true): Boolean {
        val normalized = if (targetMode == 1) 1 else 0
        val currentMode = if (useViewPagerMode) 0 else 1
        if (normalized == currentMode) return false
        exitFullScreen()
        if (persistPreference) {
            VideoPlay.layoutMode = normalized
            // video-merged-detail-play：用户主动切换，清除会话级覆盖并持久化偏好
            layoutModeOverride = -1
        }
        AppLog.put("VideoPlayerActivity switchLayoutMode: $currentMode -> $normalized")
        // 2：互斥标记（savePlayHistory/内部链短路，防切换窗口串写）
        VideoPlay.layoutSwitchInProgress = true
        try {
            // 1：直读当前位置（不等 10s 定时落库）
            val position = runCatching { VideoPlay.videoManager.currentPosition }.getOrDefault(0L)
            // 3：主线程串行释放旧容器
            if (useViewPagerMode) {
                currentFragment?.deactivatePlayer()
                currentFragment?.releasePlayer()
                currentFragment = null
                pageChangeCallback?.let { binding.viewPager.unregisterOnPageChangeCallback(it) }
                pageChangeCallback = null
                binding.viewPager.adapter = null
                videoPagerAdapter = null
                supportFragmentManager.beginTransaction().apply {
                    supportFragmentManager.fragments.filterIsInstance<VideoFragment>()
                        .forEach { remove(it) }
                    commitAllowingStateLoss()
                }
                supportFragmentManager.executePendingTransactions()
            } else {
                runCatching { playerView.getCurrentPlayer().release() }
            }
            binding.tabBar.visible()
            binding.contentFrame.visible()
            // 退出全屏后恢复根布局系统栏留白
            binding.root.requestApplyInsets()
            // 保存精确位置到 PlayHistoryStore（绕过互斥标记的强制保存）
            savePlayHistory(force = true, positionOverride = position)
            // 4：挂载新容器并起播
            if (normalized == 1) {
                setupLegacyMode()
            } else {
                switchToViewPagerMode()
            }
            // 5：PlayHistoryStore 权威恢复（延迟 2s seek，双恢复点去重）
            restorePlayHistory()
        } finally {
            // 6：清互斥标记
            VideoPlay.layoutSwitchInProgress = false
        }
        return true
    }

    /**
     * F182（2026-09-21）：带过渡反馈的布局切换入口。
     *
     * 布局切换是**重代价操作**（旧容器释放 + 新容器挂载 + 续播恢复，期间播放器区无画面），
     * 原先无任何提示，用户会把 1~2 秒空窗误判为「黑屏/坏了」并重复点击。
     *
     * 时序：置位提示 → **让出一帧**（`post`，否则「提示刚提交就被同步切换覆盖」等于没显示）
     * → 执行切换 → 保持 [LAYOUT_SWITCH_NOTICE_MS] 后自动消退（新容器起播是异步的：
     * `restorePlayHistory` 内含 2s 延迟 seek，用上界时长覆盖该窗口）。
     */
     private fun requestLayoutModeSwitch(targetMode: Int) {
        binding.root.post {
            switchLayoutMode(targetMode)
        }
    }

    /**
     * K6/W3：跨影片切换上一部/下一部（用户反馈①②）
     * 优先级：①书源播放列表队列（switchToBookFromList，内部含边界 toast）
     *        ②订阅源文章列表（switchToArticle，文章数据已切换 → 立即 bindLegacyInfo 刷新信息区）
     *        ③订阅源集数模式（rssArticles 空）→ 无跨文章上下文，按钮已隐藏
     */
    private fun switchLegacyFilm(offset: Int) {
        // add-dlna-cast REQ-08：投屏中切"上一部/下一部"先终止会话再放行
        endCastForLocalSwitch()
        val current = VideoPlay.book?.bookUrl
        val articles = VideoPlay.rssArticles
        if (current != null && VideoPlaylistHolder.containsBookUrl(current)
            && VideoPlaylistHolder.neighborOf(current, offset) != null
        ) {
            VideoPlay.switchToBookFromList(offset, playerView.getCurrentPlayer())
            return
        }
        // video-regression-fix-0906 AD-04 修订（整体考虑）：书源无跨影片邻居时降级集内切换
        // （上/下一集），与沉浸式上滑降级语义一致；越界由 upDurIndex 内部 toast
        if (VideoPlay.book != null) {
            val eps = VideoPlay.episodes
            val targetIdx = VideoPlay.chapterInVolumeIndex + offset
            if (!eps.isNullOrEmpty() && targetIdx >= 0 && targetIdx < eps.size) {
                val stdPlayer = playerView.getCurrentPlayer() as? StandardGSYVideoPlayer
                if (stdPlayer != null) {
                    VideoPlay.upDurIndex(offset, stdPlayer)
                    return
                }
            }
            toastOnUi(if (offset > 0) "已是最后一个视频" else "已到开头")
            return
        }
        if (!articles.isNullOrEmpty()) {
            val target = VideoPlay.rssArticleIndex + offset
            if (target in articles.indices) {
                VideoPlay.switchToArticle(target, playerView)
                // 文章元数据（title/image/description）已同步切换，立即刷新信息区
                bindLegacyInfo()
            } else {
                toastOnUi(if (offset > 0) "已是最后一个" else "已是第一个")
            }
        } else {
            toastOnUi(if (offset > 0) "暂无下一部" else "暂无上一部")
        }
    }

    /**
     * video-player-redesign：上一部/下一部已移入播放器更多菜单，始终可见。
     * 邻居存在性由 switchLegacyFilm 内部兜底处理，本函数保留为空操作兼容既有调用点。
     */
    private fun upNextFilmVisible() {
        // 保留空操作：prev/next 菜单项不再随邻居状态显隐
    }

    /**
     * video-playlist-continuity：页面落点统一处理（仅在 SCROLL_STATE_IDLE 时调用）
     *
     * 快速滑动防错乱：滑动过程中 onPageSelected 的中间页不再立即写索引/改标题/触发切换，
     * 防止 1) 中间页污染 VideoPlay 索引与标题；2) 快速越过末集时占位页提前触发跨影片切换，
     * 数据集崩缩导致 ViewPager 页面被强拽、标题与内容错乱。
     */
    private fun handlePageSelected(position: Int) {
        // add-dlna-cast REQ-08：投屏中滑动切文章/切集先终止会话再放行
        endCastForLocalSwitch()
        // 旧 Fragment 暂停
        currentFragment?.deactivatePlayer()
        // video-booksource-align-rss AD-01：书源占位页/集数索引映射分支删除（单页化后
        // ViewPager 恒 1 页无滑动，跨影片切换走手势层 switchToBookFromList + 显式激活链）
        // 根据数据源更新索引（文章模式 vs 集数模式），
        // 并同步底部集数/线路列表选中态（停稳后落点集必须高亮跟随）
        when {
            !VideoPlay.rssArticles.isNullOrEmpty() -> {
                VideoPlay.rssArticleIndex = position
                // 文章模式集数/线路选择器由 UP_VIDEO_INFO 事件整体重建，此处无需刷新
            }
            VideoPlay.book != null -> {
                // 书源单页：position 恒 0，集索引权威链为 initSource/playBookEpisode，不映射
                upEpisodesView()
            }
            else -> {
                VideoPlay.rssEpisodeIndex = position
                upRssEpisodesView()
            }
        }
        // 获取新 Fragment
        val fragment = getVideoFragment(position)
        currentFragment = fragment
        // 激活播放（playerView 可能未就绪，由 onFragmentViewReady 兜底）
        if (fragment?.playerView != null) {
            fragment.activatePlayer()
            completeFloatingPlayerRestore()
        }
        // 更新标题（适配文章模式/集数模式/书源单页模式）
        composeTitle = when {
            !VideoPlay.rssArticles.isNullOrEmpty() ->
                VideoPlay.rssArticles?.getOrNull(position)?.title ?: ""
            VideoPlay.book != null ->
                VideoPlay.displayEpisodeTitle(VideoPlay.episodes?.getOrNull(VideoPlay.chapterInVolumeIndex)?.title)
            !VideoPlay.rssEpisodes.isNullOrEmpty() ->
                VideoPlay.rssEpisodes?.getOrNull(position)?.title ?: VideoPlay.videoTitle ?: ""
            else -> VideoPlay.videoTitle ?: ""
        }
        // 左下角标题同步：滑动停稳后当前 Fragment 的 tv_video_title 必须与头部标题一致
        currentFragment?.updateVideoTitle(composeTitle)
        // 阶段8 F9：滑到最后一个文章时触发分页加载
        val articles = VideoPlay.rssArticles
        if (!articles.isNullOrEmpty() && position == articles.size - 1) {
            VideoPlay.loadMoreArticles()
        }
    }

    /**
     * R3 沉浸竖滑风格：Fragment 视图就绪回调
     *
     * VideoFragment.onViewCreated 中调用，确保 playerView 已初始化后再激活播放。
     * 解决 ViewPager2 创建 Fragment 异步时序问题：onPageSelected 可能在 Fragment 视图创建前触发。
     */
    fun onFragmentViewReady(fragment: VideoFragment, position: Int) {
        if (!useViewPagerMode) return
        if (position == binding.viewPager.currentItem && currentFragment == null) {
            // 首次就绪：激活播放
            currentFragment = fragment
            fragment.activatePlayer()
            completeFloatingPlayerRestore()
        } else if (position == binding.viewPager.currentItem) {
            // 当前页 Fragment 重建（如回收后恢复）：也需要激活播放
            // Bug修复：原代码只设置 currentFragment 不调用 activatePlayer，
            // 导致 onPageSelected 在 Fragment 视图创建前触发时（playerView=null 跳过 activatePlayer），
            // onFragmentViewReady 兜底也不激活播放，视频永远不播放
            currentFragment = fragment
            fragment.activatePlayer()
            completeFloatingPlayerRestore()
        }
        // 非当前页 Fragment 就绪：不做操作，等 onPageSelected 触发
    }

    /**
     * R3 沉浸竖滑风格：获取指定位置的 VideoFragment
     */
    private fun getVideoFragment(position: Int): VideoFragment? {
        return supportFragmentManager.findFragmentByTag("f$position") as? VideoFragment
    }

    /**
     * video-booksource-align-rss AD-02/AD-05：书源单页模式垂直滑动接线
     *
     * VideoFragment 手势层检测到垂直 fling 时回调（书源模式 ViewPager 已禁滑，
     * 由本方法驱动列表切换）；上滑(velocityY<0)=列表下一影片，下滑=上一影片。
     * 订阅源文章/集数模式不走此路径（其垂直滑动由 ViewPager2 翻页消费）。
     */
    fun onBookVerticalFling(velocityY: Float) {
        if (!useViewPagerMode) return
        if (VideoPlay.book == null) return
        // add-dlna-cast REQ-08：投屏中竖滑切影片先终止会话再放行
        endCastForLocalSwitch()
        // video-regression-fix-0906 AD-04：播放器未就绪时 toast 明示，不再静默无反应
        val player = currentFragment?.playerView?.currentPlayer ?: run {
            splitties.init.appCtx.toastOnUi("播放器尚未就绪，请稍候再滑动")
            return
        }
        if (velocityY < 0) {
            VideoPlay.switchToBookFromList(+1, player)
        } else {
            VideoPlay.switchToBookFromList(-1, player)
        }
    }

    /**
     * R3 沉浸竖滑风格：线路切换后更新 ViewPager2
     */
    fun onRssRouteChangedForViewPager() {
        // 先归位到 0 再 notify：若先 notify，ViewPager2 同步期间 currentItem 可能仍指向
        // 已收缩数据之外的旧位置，预取帧校验越界（与 ARTICLES_LOADED 越界插入同类风险）
        binding.viewPager.setCurrentItem(0, false)
        videoPagerAdapter?.notifyDataSetChanged()
    }

    private fun initView() {
        if (isViewInitialized) {
            // onNewIntent 重初始化时已初始化过，避免重复注册 ViewModel 观察者
            return
        }
        isViewInitialized = true
        viewModel.upStarMenuData.observe(this) { upStarMenu() }
        binding.root.setBackgroundColor(backgroundColor)
        // 非全屏时为根布局顶部/底部留出系统栏（状态栏/导航栏）空间，避免播放器画面覆盖顶部通知栏；
        // 全屏沉浸时由 isFullScreen 状态清除留白，由实时 insets 共同决定
        binding.root.setOnApplyWindowInsetsListenerCompat { _, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            applyRootSystemBarInset(insets.top, insets.bottom)
            windowInsets
        }
        // P0-1: 统一 ViewPager2 模式，旧版 UI 初始化全部移除
        // Fragment 自行管理播放器和控件，设置面板由 VideoSettingsPanel 提供
        // 返回按钮由播放器覆盖按钮直接委托 onBackPressedDispatcher
    }

    /**
     * video-player-redesign：播放器覆盖按钮 + Tab 栏初始化。
     *
     * - 返回按钮（播放器左上）：委托 onBackPressedDispatcher（全屏退出全屏，非全屏 finish）
     * - 更多按钮（播放器右上）：PopupMenu，承载投屏/设置/源操作等
     * - Tab 栏：简介/推荐/换源切换 + 弹幕开关 + 收藏
     */
    private fun initPlayerOverlay() {
        // Set after inflation: View construction can call the override before its helper exists.
        binding.scrollViewR.isNestedScrollingEnabled = false
        composeTitle = VideoPlay.videoTitle ?: ""
        updateSourceDependentMenu()

        binding.btnPlayerBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        binding.btnPlayerMore.setOnClickListener { anchor ->
            showMoreMenu(anchor)
        }

        binding.tabIntro.setOnClickListener { switchTab(0) }
        binding.tabRecommend.setOnClickListener { switchTab(1) }
        binding.tabSource.setOnClickListener { switchTab(2) }
        binding.btnTabDanmaku.setOnClickListener {
            val player = if (useViewPagerMode) currentFragment?.playerView else playerView.getCurrentPlayer()
            player?.toggleDanmakuShow()
            updateTabDanmakuState()
        }
        updateTabDanmakuState()
        binding.btnTabDownload.setOnClickListener { downloadCurrentVideo() }
        binding.btnTabFloat.setOnClickListener { startFloatingWindow() }

        binding.btnFavorite.setOnClickListener { onPlayerFavoriteClicked() }
        binding.btnViewAll.setOnClickListener { showEpisodeListDialog() }
        binding.btnEpisodeSort.setOnClickListener {
            episodesReversed = !episodesReversed
            bindLegacyInfo()
        }

        switchTab(0)
    }

    private fun updateTabDanmakuState() {
        val showing = VideoPlay.danmakuShow
        binding.btnTabDanmaku.isSelected = showing
        binding.btnTabDanmaku.setImageResource(if (showing) R.drawable.ic_danmaku else R.drawable.ic_danmaku_off)
        binding.btnTabDanmaku.contentDescription = getString(
            if (showing) R.string.video_danmaku_off else R.string.video_danmaku_on
        )
    }

    /** Tab 切换：更新选中态 + 内容区显隐 + 按需加载数据 */
    private fun switchTab(tab: Int) {
        currentTab = tab
        val primary = ContextCompat.getColor(this, R.color.primary)
        val summary = ContextCompat.getColor(this, R.color.tv_text_summary)
        binding.tabIntro.setTextColor(if (tab == 0) primary else summary)
        binding.tabRecommend.setTextColor(if (tab == 1) primary else summary)
        binding.tabSource.setTextColor(if (tab == 2) primary else summary)
        binding.introScroll.visibility = if (tab == 0) View.VISIBLE else View.GONE
        binding.recommendList.visibility = if (tab == 1) View.VISIBLE else View.GONE
        binding.sourceSwitchList.visibility = if (tab == 2) View.VISIBLE else View.GONE
        if (tab == 1 && !recommendLoaded) loadRecommend()
        if (tab == 2 && !sourceSwitchLoaded) loadSourceSwitch()
    }

    /** 推荐 Tab：调用当前源 home() 获取推荐影视，填充网格列表 */
    private fun loadRecommend() {
        val pluginId = VideoPlay.pyEpisodesPluginId ?: return
        lifecycleScope.launch {
            try {
                val info = VideoSourceRegistry.getSourceInfo(pluginId) ?: return@launch
                val source = VideoSourceRegistry.createSource(info) ?: return@launch
                val (_, recommends) = source.home()
                if (recommends.isNotEmpty()) {
                    binding.recommendList.layoutManager = GridLayoutManager(this@VideoPlayerActivity, 3)
                    val adapter = VideoRecommendAdapter(recommends) { item ->
                        playVideoFromSource(pluginId, item)
                    }
                    binding.recommendList.adapter = adapter
                    recommendLoaded = true
                }
            } catch (e: Exception) {
                AppLog.put("loadRecommend failed: $pluginId", e)
            }
        }
    }

    /** 换源 Tab：搜索视频类书源和 py 源当前片名，结果按源完成即增量显示 */
    private fun loadSourceSwitch() {
        val keyword = VideoPlay.currentShowTitle()?.trim().orEmpty()
        if (keyword.isBlank()) return
        val currentPluginId = VideoPlay.pyEpisodesPluginId
        val currentBookOrigin = VideoPlay.book?.origin
        sourceSwitchJob?.cancel()
        sourceSwitchLoaded = true
        val entries = mutableListOf<VideoSourceSwitchEntry>()
        binding.sourceSwitchList.layoutManager = LinearLayoutManager(this@VideoPlayerActivity)
        val adapter = VideoSourceSwitchAdapter(emptyList()) { entry ->
            val bookUrl = entry.bookUrl
            if (bookUrl != null) {
                openBookSourceVideo(bookUrl)
            } else {
                val pluginId = entry.item.sourceId.ifBlank { currentPluginId.orEmpty() }
                if (pluginId.isNotEmpty()) playVideoFromSource(pluginId, entry.item)
            }
        }
        binding.sourceSwitchList.adapter = adapter
        sourceSwitchJob = lifecycleScope.launch {
            try {
                val pyInfos = withContext(IO) {
                    VideoSourceRegistry.listSources().filter { it.id != currentPluginId }
                }
                val bookParts = withContext(IO) {
                    appDb.bookSourceDao.allEnabledPart.filter {
                        it.hasSearchUrl &&
                            it.bookSourceType == BookSourceType.video &&
                            it.bookSourceUrl != currentBookOrigin
                    }
                }
                coroutineScope {
                    val permits = Semaphore(AppConfig.searchThreadCount.coerceIn(1, 32))
                    fun publish(entry: VideoSourceSwitchEntry?) {
                        if (entry == null) return
                        entries.add(entry)
                        adapter.updateData(entries.toList())
                    }
                    pyInfos.forEach { info ->
                        launch {
                            val entry = withContext(IO) {
                                permits.withPermit {
                                    try {
                                        withTimeoutOrNull(30_000L) {
                                            val src = VideoSourceRegistry.createSource(info)
                                                ?: return@withTimeoutOrNull null
                                            src.search(keyword, 1).firstOrNull()?.let { item ->
                                                VideoSourceSwitchEntry(
                                                    item = item.copy(sourceId = info.id),
                                                    sourceName = info.name,
                                                )
                                            }
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        AppLog.put("loadSourceSwitch search failed: ${info.id}", e)
                                        null
                                    }
                                }
                            }
                            publish(entry)
                        }
                    }
                    bookParts.forEach { part ->
                        launch {
                            val entry = withContext(IO) {
                                permits.withPermit {
                                    try {
                                        withTimeoutOrNull(30_000L) {
                                            val source = appDb.bookSourceDao
                                                .getBookSource(part.bookSourceUrl)
                                                ?: return@withTimeoutOrNull null
                                            val book = WebBook.searchBookAwait(source, keyword, 1)
                                                .firstOrNull() ?: return@withTimeoutOrNull null
                                            VideoSourceSwitchEntry(
                                                item = VideoItem(
                                                    id = book.bookUrl,
                                                    title = book.name,
                                                    url = book.bookUrl,
                                                    pic = book.coverUrl.orEmpty(),
                                                    remarks = listOfNotNull(
                                                        book.author.takeIf { it.isNotBlank() },
                                                        book.kind?.takeIf { it.isNotBlank() },
                                                    ).joinToString(" · "),
                                                    sourceId = source.bookSourceUrl,
                                                ),
                                                sourceName = source.bookSourceName,
                                                bookUrl = book.bookUrl,
                                            )
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        AppLog.put(
                                            "loadSourceSwitch book search failed: ${part.bookSourceUrl}",
                                            e,
                                        )
                                        null
                                    }
                                }
                            }
                            publish(entry)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.put("loadSourceSwitch failed", e)
            }
        }
    }

    /** 切换影片/新意图时清空换源结果，避免沿用上一部影片的检索列表 */
    private fun resetSourceSwitchState() {
        sourceSwitchJob?.cancel()
        sourceSwitchJob = null
        sourceSwitchLoaded = false
        binding.sourceSwitchList.adapter = null
    }

    /** 换源点击视频书源结果：以书源视频合并布局重新打开播放页 */
    private fun openBookSourceVideo(bookUrl: String) {
        lifecycleScope.launch {
            val inBookshelf = withContext(IO) {
                appDb.bookDao.getBook(bookUrl)?.isNotShelf == false
            }
            startActivity<VideoPlayerActivity> {
                putExtra("bookUrl", bookUrl)
                putExtra("inBookshelf", inBookshelf)
                putExtra(PreferKey.layoutModeOverride, 1)
            }
        }
    }

    /** 播放推荐/换源条目：解析详情取播放地址，启动新播放会话 */
    private fun playVideoFromSource(pluginId: String, item: VideoItem) {
        lifecycleScope.launch {
            try {
                val info = VideoSourceRegistry.getSourceInfo(pluginId) ?: return@launch
                val source = VideoSourceRegistry.createSource(info) ?: return@launch
                val detail = source.detail(item.id)
                val firstLine = detail.playLines.firstOrNull() ?: return@launch
                val result = source.play(firstLine.url, firstLine.flag)
                val resolvedUrl = result.url.ifBlank { firstLine.url }
                if (resolvedUrl.isNotEmpty()) {
                    val episodesJson = org.json.JSONArray().apply {
                        detail.playLines.forEach { line ->
                            put(org.json.JSONObject().apply {
                                put("title", line.name)
                                put("url", line.url)
                                put("flag", line.flag)
                            })
                        }
                    }.toString()
                    startActivity(
                        android.content.Intent(this@VideoPlayerActivity, VideoPlayerActivity::class.java)
                            .putExtra("videoUrl", resolvedUrl)
                            .putExtra("videoTitle", item.title)
                            .putExtra("episodesJson", episodesJson)
                            .putExtra("pyPluginId", pluginId)
                            .putExtra("initialEpisodeIndex", 0)
                            .putExtra(PreferKey.layoutModeOverride, 1)
                    )
                }
            } catch (e: Exception) {
                AppLog.put("playVideoFromSource failed: $pluginId", e)
            }
        }
    }

    fun showPlayerMenu(anchor: View) {
        showMoreMenu(anchor)
    }

    /** 更多菜单：PopupMenu，镜像原 Compose AppDropdownMenu 的菜单项 */
    private fun showMoreMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        val menu = popup.menu
        menu.add(Menu.NONE, 1, Menu.NONE, R.string.float_window)
        if (DlnaCastManager.isEntryAvailable()) {
            menu.add(Menu.NONE, 2, Menu.NONE, R.string.dlna_cast)
        }
        menu.add(Menu.NONE, 3, Menu.NONE, R.string.config_settings)
        if (showLogin) {
            menu.add(Menu.NONE, 4, Menu.NONE, R.string.login)
        }
        if (showRefresh) {
            menu.add(Menu.NONE, 5, Menu.NONE, R.string.refresh)
        }
        if (showCustomBtn) {
            menu.add(Menu.NONE, 6, Menu.NONE, R.string.custom_button)
        }
        menu.add(Menu.NONE, 7, Menu.NONE, R.string.copy_play_url)
        menu.add(Menu.NONE, 8, Menu.NONE, R.string.open_in_browser)
        menu.add(Menu.NONE, 9, Menu.NONE, R.string.open_other_video_player)
        if (showChangeSource) {
            menu.add(Menu.NONE, 10, Menu.NONE, R.string.change_source)
        }
        menu.add(Menu.NONE, 11, Menu.NONE, R.string.edit_book_source)
        menu.add(Menu.NONE, 12, Menu.NONE, R.string.log)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> startFloatingWindow()
                2 -> openCastPanel()
                3 -> showDialogFragment(
                    SettingsDialog(this).apply {
                        onLayoutModeSelected = { target -> requestLayoutModeSwitch(target) }
                    }
                )
                4 -> openSourceLogin()
                5 -> recreate()
                6 -> clickCustomButton()
                7 -> copyVideoUrl()
                8 -> openVideoInBrowser()
                9 -> openInOtherPlayer()
                10 -> showDialogFragment(ChangeRssArticleSourceDialog())
                11 -> editSource()
                12 -> showDialogFragment<AppLogDialog>()
            }
            true
        }
        popup.show()
    }

    /** 下载当前播放视频（原底部下载按钮逻辑迁移） */
    private fun downloadCurrentVideo() {
        val url = VideoPlay.videoUrl
        if (url.isNullOrBlank() || url.startsWith("file://")) {
            toastOnUi(getString(R.string.video_no_play_url))
            return
        }
        val taskType = if (url.endsWith(".m3u8")) {
            io.legado.app.service.DownloadTaskType.HLS
        } else {
            io.legado.app.service.DownloadTaskType.DIRECT
        }
        io.legado.app.model.Download.start(this, url, VideoPlay.videoTitle ?: "", taskType, VideoPlay.currentPlayHeaders)
        toastOnUi(getString(R.string.action_download))
    }

    /** 查看全部：弹窗展示完整选集列表 */
    private fun showEpisodeListDialog() {
        val episodes = when {
            VideoPlay.book != null -> VideoPlay.episodes?.map { it.title } ?: emptyList()
            !VideoPlay.rssEpisodes.isNullOrEmpty() -> VideoPlay.rssEpisodes?.map { it.title } ?: emptyList()
            else -> emptyList()
        }
        if (episodes.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle(R.string.video_section_episodes)
            .setNeutralButton(R.string.reverse_toc) { _, _ ->
                episodesReversed = !episodesReversed
                bindLegacyInfo()
            }
            .setItems((if (episodesReversed) episodes.reversed() else episodes).toTypedArray()) { _, position ->
                val which = if (episodesReversed) episodes.lastIndex - position else position
                when {
                    VideoPlay.book != null && VideoPlay.episodes != null -> {
                        if (which != VideoPlay.chapterInVolumeIndex) {
                            endCastForLocalSwitch()
                            VideoPlay.chapterInVolumeIndex = which
                            VideoPlay.saveRead(0)
                            upEpisodesView()
                            VideoPlay.startPlay(playerView)
                        }
                    }
                    !VideoPlay.rssEpisodes.isNullOrEmpty() -> {
                        if (which != VideoPlay.rssEpisodeIndex) {
                            endCastForLocalSwitch()
                            val episode = VideoPlay.rssEpisodes!![which]
                            VideoPlay.rssEpisodeIndex = which
                            VideoPlay.playRssEpisode(playerView, episode)
                            upRssEpisodesView()
                        }
                    }
                }
            }
            .show()
    }

    /**
     * 源相关菜单项可见性（源初始化完成/编辑返回后刷新）
     */
    private fun updateSourceDependentMenu() {
        showCustomBtn = (VideoPlay.source as? BookSource)?.customButton == true
        showRefresh = VideoPlay.source is RssSource
        showLogin = !VideoPlay.source?.loginUrl.isNullOrBlank()
        showChangeSource = (RssSearchSourceHolder.articles?.size ?: 0) > 1
    }

    // ==================== 下拉菜单动作实现（迁移自 onCompatOptionsItemSelected） ====================

    private fun clickCustomButton() {
        (VideoPlay.source as? BookSource)?.let { source ->
            VideoPlay.book?.let { book ->
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_CUSTOM_BUTTON,
                    source,
                    book,
                    VideoPlay.chapter,
                    BookType.video
                )
            }
        }
    }

    private fun openSourceLogin() {
        VideoPlay.source?.let { s ->
            when (s) {
                is BookSource -> startActivity<SourceLoginActivity> {
                    putExtra("bookType", BookType.video)
                }
                is RssSource -> startActivity<SourceLoginActivity> {
                    putExtra("type", "rssSource")
                    putExtra("key", s.getKey())
                }
            }
        }
    }

    /**
     * add-dlna-cast REQ-01 / REQ-03：打开投屏面板。
     *
     * 顺序：先拉起投屏前台服务（承载发现 / 代理 / 轮询的保活），再展示设备面板。
     * 若已有会话在跑，面板因"状态唯一来源"（[DlnaCastManager.state]）会直接落到控制态，
     * 而不是重新发现设备（REQ-03 Scenario「投屏中重新打开面板」）。
     */
    private fun openCastPanel() {
        if (VideoPlay.videoUrl.isNullOrBlank()) {
            toastOnUi(getString(R.string.video_no_play_url))
            return
        }
        DlnaCastService.start(this)
        showDialogFragment(DlnaCastDialog())
    }

    /**
     * add-dlna-cast REQ-08 / AD-07：切集/换线路/换文章等本地切换的前置拦截。
     *
     * 投屏会话存活（CASTING 或 CONNECTING）时：先终止会话（Stop 下发 + 代理注销 +
     * 服务停止），再放行本地切换，并回到投屏面板供用户重新点投屏（不做静默续投）。
     *
     * @return true 表示终止了一个投屏会话
     */
    private fun endCastForLocalSwitch(): Boolean {
        if (!DlnaCastManager.isSessionBusy()) return false
        DlnaCastManager.stopByUser()
        toastOnUi(getString(R.string.dlna_stopped_local_paused))
        openCastPanel()
        return true
    }

    private fun copyVideoUrl() {
        val url = VideoPlay.videoUrl
        if (url.isNullOrBlank()) {
            this.toastOnUi(getString(R.string.video_no_play_url))
            return
        }
        VideoPlay.book?.let {
            SourceCallBack.callBackBtn(
                this,
                SourceCallBack.CLICK_COPY_PLAY_URL,
                VideoPlay.source as? BookSource,
                it,
                VideoPlay.chapter,
                BookType.video,
                url
            ) {
                sendToClip(url)
            }
        }
    }

    private fun openVideoInBrowser() {
        // 浏览器打开：优先用视频URL，其次用 RSS 文章链接
        val url = VideoPlay.videoUrl
            ?: VideoPlay.rssArticles?.getOrNull(VideoPlay.rssArticleIndex)?.link
        if (url.isNullOrBlank()) {
            this.toastOnUi(getString(R.string.video_no_available_url))
        } else {
            openUrl(url)
        }
    }

    private fun openInOtherPlayer() {
        val url = VideoPlay.videoUrl
        if (url.isNullOrBlank()) {
            this.toastOnUi(getString(R.string.video_no_play_url))
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(url.toUri(), "video/*")
        }
        startActivity(intent)
    }

    private fun editSource() {
        VideoPlay.source?.let { s ->
            when (s) {
                is BookSource -> bookSourceEditResult.launch {
                    putExtra("sourceUrl", s.getKey())
                }
                is RssSource -> rssSourceEditResult.launch {
                    putExtra("sourceUrl", s.getKey())
                }
            }
        }
    }

    private fun showBook(book: Book) {
        showCover(book)
        bindLegacyMetadata(
            book.name,
            book.latestChapterTitle?.takeIf { it.isNotBlank() }
                ?: VideoPlay.episodes?.lastOrNull()?.title,
            VideoMeta(
                director = book.getVariable("director").ifBlank {
                    Regex("导演[：:]\\s*([^\\r\\n；;]+)").find(book.intro.orEmpty())?.groupValues?.get(1).orEmpty()
                },
                actor = book.author
            )
        )
        showBookIntro(book)
    }

    inner class CustomWebViewClient : SilentSslWebViewClient() {
        private val jsStr = getInjectionString
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            request?.let {
                val uri = it.url
                return when (uri.scheme) {
                    "http", "https" -> false
                    "legado", "yuedu" -> {
                        startActivity<OnLineImportActivity> {
                            data = uri
                        }
                        true
                    }

                    else -> {
                        binding.root.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                            openUrl(uri)
                        }
                        true
                    }
                }
            }
            return true
        }
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            view?.evaluateJavascript(jsStr, null)
        }
        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            view?.post {
                binding.tvIntroContainer.requestLayout()
            }
        }
    }

    private fun showBookIntro(book: Book) {
        val intro = book.getDisplayIntro()
        if (intro?.startsWith("<useweb>") == true) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 8) {
                showPlainIntro(intro)
                return
            }
            val html = intro.substring(8, lastIndex)
            val pooledWebView = this.pooledWebView ?: let{
                val pooledWebView = WebViewPool.acquire(this)
                val webView = pooledWebView.realWebView
                webView.onResume()
                webView.webViewClient = CustomWebViewClient()
                webView.addJavascriptInterface(WebCacheManager, nameCache)
                VideoPlay.source?.let {
                    webView.addJavascriptInterface(it, nameSource)
                    val webJsExtensions = WebJsExtensions(it, null, webView)
                    webView.addJavascriptInterface(webJsExtensions, nameJava)
                }
                pooledWebView
            }
            val webView = pooledWebView.realWebView
            if (initIntroView || this.pooledWebView == null) {
                initIntroView = false
                this.pooledWebView = pooledWebView
                binding.tvIntroContainer.removeAllViews()
                binding.tvIntroContainer.addView(webView)
            }
            val bookUrl = VideoPlay.book?.bookUrl
                ?.takeIf { it.startsWith("http", true) }
                ?.substringBefore(",")
            webView.loadDataWithBaseURL(bookUrl, html, "text/html", "utf-8", bookUrl)
            return
        }
        if (introTextView.parent !== binding.tvIntroContainer || pooledWebView != null) {
            destroyWeb()
            binding.tvIntroContainer.removeAllViews()
            binding.tvIntroContainer.addView(introTextView)
        }
        if (intro.isNullOrBlank()) {
            introTextView.text = ""
            return
        }
        val tvIntro = introTextView
        if (intro.startsWith("<usehtml>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 9) {
                tvIntro.text = intro
                return
            }
            val html = intro.substring(9, lastIndex)
            tvIntro.setHtml(
                html,
                glideImageGetter,
                textViewTagHandler,
                imgOnLongClickListener = {
                    showDialogFragment(PhotoDialog(it, VideoPlay.source?.getKey()))
                },
                imgOnClickListener = {
                    viewModel.onButtonClick(this@VideoPlayerActivity, "info image" , it)
                }
            )
        } else if (intro.startsWith("<md>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 4) {
                tvIntro.text = intro
                return
            }
            val mark = intro.substring(4, lastIndex)
            lifecycleScope.launch {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    tvIntro.setTextClassifier(TextClassifier.NO_OP)
                }
                val context = this@VideoPlayerActivity
                val markwon: Markwon
                val markdown = withContext(IO) {
                    markwon = Markwon.builder(context)
                        .usePlugin(
                            GlideImagesPlugin.create(
                                Glide.with(context)
                                    .applyDefaultRequestOptions(
                                        RequestOptions()
                                            .override(imgAvailableWidth)
                                            .encodeQuality(88)
                                    )
                            )
                        )
                        .usePlugin(HtmlPlugin.create())
                        .usePlugin(TablePlugin.create(context))
                        .build()
                    markwon.toMarkdown(mark)
                }
                tvIntro.setMarkdown(
                    markwon,
                    markdown,
                    imgOnLongClickListener = { source ->
                        showDialogFragment(PhotoDialog(source, VideoPlay.source?.getKey()))
                    }
                )
            }
        } else {
            tvIntro.text = intro
        }
    }

    private fun showCover(book: Book) {
        binding.ivCover.load(book, false)
    }

    private fun showToc(toc: List<BookChapter>) {
        binding.chaptersContainer.visible()
        binding.chapters.visible()
        binding.tvEpisodeLabel.visible()
        val recyclerView = binding.chapters
        recyclerView.layoutManager = GridLayoutManager(this, 4)
        val displayed = if (episodesReversed) toc.reversed() else toc
        val selected = if (episodesReversed) toc.lastIndex - VideoPlay.chapterInVolumeIndex else VideoPlay.chapterInVolumeIndex
        val adapter = ChapterAdapter(displayed, selected, false,
            R.layout.item_video_episode) { chapter, position ->
            val index = if (episodesReversed) toc.lastIndex - position else position
            if (index != VideoPlay.chapterInVolumeIndex) {
                // add-dlna-cast REQ-08：投屏中选集先终止会话再放行
                endCastForLocalSwitch()
                VideoPlay.chapterInVolumeIndex = index
                VideoPlay.saveRead(0)
                upEpisodesView()
                VideoPlay.startPlay(playerView)
            }
        }
        recyclerView.adapter = adapter
        upEpisodeLabelPosition(toc.size)
        scrollToDurChapter(recyclerView, VideoPlay.chapterInVolumeIndex)
    }

    /**
     * R3 多线路支持：显示线路选择器
     *
     * 复用 binding.volumes（RecyclerView）显示线路列表，与书源卷选择器 UI 一致。
     * 线路数>1时显示线路选择器；线路数==1时隐藏线路选择器只显示集数。
     */
    private fun showRssRoutes(routes: List<RssRoute>) {
        binding.chaptersContainer.visible()
        if (routes.size > 1) {
            // 多线路：显示线路选择器
            binding.volumes.visible()
            binding.tvRouteLabel.visible()
            val layoutManager = FlexboxLayoutManager(this).apply { flexWrap = FlexWrap.WRAP }
            binding.volumes.layoutManager = layoutManager
            val routeNames = routes.map { it.name }
            val adapter = RssRouteAdapter(routeNames, VideoPlay.rssRouteIndex) { _, index ->
                if (index != VideoPlay.rssRouteIndex) {
                    // add-dlna-cast REQ-08：投屏中换线路先终止会话再放行
                    endCastForLocalSwitch()
                    if (VideoPlay.isNewRoutesMode()) {
                        // 新模式：异步按需采集（switchToRoute 内部处理播放+UI更新）
                        VideoPlay.switchToRoute(index, playerView)
                        upRssRoutesView()
                    } else {
                        // 旧模式：内存切换
                        val episode = VideoPlay.switchRssRoute(index)
                        if (episode != null) {
                            upRssRoutesView()
                            VideoPlay.playRssEpisode(playerView, episode)
                            upRssEpisodesView()
                        }
                    }
                }
            }
            binding.volumes.adapter = adapter
            scrollToDurChapter(binding.volumes, VideoPlay.rssRouteIndex)
        } else {
            // 单线路：隐藏线路选择器
            binding.volumes.gone()
            binding.tvRouteLabel.gone()
        }
        // 显示当前线路的集数列表
        val episodes = VideoPlay.rssEpisodes?.takeIf { it.isNotEmpty() }
            ?: routes.getOrNull(VideoPlay.rssRouteIndex)?.episodes
        if (!episodes.isNullOrEmpty()) {
            binding.chapters.visible()
            showRssEpisodes(episodes)
        } else {
            binding.chapters.gone()
            binding.tvEpisodeLabel.gone()
        }
    }

    /**
     * R3 多线路支持：更新线路选择器选中位置
     */
    private fun upRssRoutesView() {
        val routes = VideoPlay.rssRoutes
        if (!routes.isNullOrEmpty() && routes.size > 1) {
            val adapter = binding.volumes.adapter as? RssRouteAdapter
            adapter?.updateSelectedPosition(VideoPlay.rssRouteIndex)
            scrollToDurChapter(binding.volumes, VideoPlay.rssRouteIndex)
            // 更新集数列表
            val episodes = routes.getOrNull(VideoPlay.rssRouteIndex)?.episodes
            if (!episodes.isNullOrEmpty()) {
                showRssEpisodes(episodes)
            }
        }
    }

    /**
     * R1 多集选择播放：显示订阅源多集列表
     *
     * 复用 binding.chapters（RecyclerView），与书源集数列表 UI 一致
     */
    private fun showRssEpisodes(episodes: List<RssEpisode>) {
        binding.chaptersContainer.visible()
        binding.chapters.visible()
        binding.tvEpisodeLabel.visible()
        val recyclerView = binding.chapters
        recyclerView.layoutManager = GridLayoutManager(this, 4)
        val adapter = RssEpisodeAdapter(
            if (episodesReversed) episodes.reversed() else episodes,
            if (episodesReversed) episodes.lastIndex - VideoPlay.rssEpisodeIndex else VideoPlay.rssEpisodeIndex, true
        ) { episode, position ->
            val index = if (episodesReversed) episodes.lastIndex - position else position
            if (index != VideoPlay.rssEpisodeIndex) {
                // add-dlna-cast REQ-08：投屏中选集先终止会话再放行
                endCastForLocalSwitch()
                VideoPlay.rssEpisodeIndex = index
                VideoPlay.playRssEpisode(playerView, episode)
                upRssEpisodesView()
            }
        }
        recyclerView.adapter = adapter
        // F183：区块标题补位置计数（与信息区 video_playlist_position_episode 同源同串）
        upEpisodeLabelPosition(episodes.size)
        loadWatchedEpisodes(adapter)
        scrollToDurChapter(recyclerView, VideoPlay.rssEpisodeIndex)
    }

    /** 同步选集总数和当前显示顺序。 */
    private fun upEpisodeLabelPosition(total: Int) {
        if (total <= 0) return
        binding.tvEpisodeLabel.text = getString(R.string.video_episode_total_count, total)
        binding.btnEpisodeSort.setText(if (episodesReversed)
            R.string.video_episode_order_descending else R.string.video_episode_order_ascending)
    }

    /**
     * F183（2026-09-21）：异步补「已看」态。
     *
     * 键为 `PlayHistoryStore` 存的集原始 URL（= `VideoPlay.historyKeyUrl`，多线路多集模式下即
     * `RssEpisode.url`）⇒ 可直接与选集列表的 `episode.url` 比对。查询失败/历史关闭时返回空集，
     * 列表退回既有两态（当前 / 未看），不产生视觉回退。
     */
    private fun loadWatchedEpisodes(adapter: RssEpisodeAdapter) {
        val articleUrl = getCurrentArticleUrl()
        if (articleUrl.isBlank()) return
        lifecycleScope.launch {
            val watched = PlayHistoryStore.watchedVideoUrls(articleUrl)
            if (watched.isEmpty()) return@launch
            adapter.watchedUrls = watched
        }
    }

    /**
     * R1 多集选择播放：更新订阅源多集列表选中位置
     */
    private fun upRssEpisodesView() {
        val episodes = VideoPlay.rssEpisodes
        if (!episodes.isNullOrEmpty()) {
            val adapter = binding.chapters.adapter as? RssEpisodeAdapter
            adapter?.updateSelectedPosition(if (episodesReversed) episodes.lastIndex - VideoPlay.rssEpisodeIndex else VideoPlay.rssEpisodeIndex)
            // F183：切集同步刷新位置计数
            upEpisodeLabelPosition(episodes.size)
            scrollToDurChapter(binding.chapters, VideoPlay.rssEpisodeIndex)
        }
    }

    private fun showVolumes(volumes: List<BookChapter>) {
        // 书源卷结构 = 线路（video-booksource-multiroute），W2-B3 区块标题
        binding.tvRouteLabel.visible()
        binding.volumes.visible()
        val recyclerView = binding.volumes
        val layoutManager = FlexboxLayoutManager(this).apply { flexWrap = FlexWrap.WRAP }
        recyclerView.layoutManager = layoutManager
        val adapter = ChapterAdapter(volumes,VideoPlay.durVolumeIndex, true) { chapter, index ->
            if (index != VideoPlay.durVolumeIndex) {
                // add-dlna-cast REQ-08：投屏中切线路（卷）先终止会话再放行
                endCastForLocalSwitch()
                VideoPlay.switchBookRoute(index, playerView.getCurrentPlayer())
                if (VideoPlay.episodes.isNullOrEmpty()) {
                    binding.chapters.visibility = View.GONE
                } else {
                    binding.chapters.visibility = View.VISIBLE
                    showToc(VideoPlay.episodes!!)
                }
                VideoPlay.saveRead(0)
                upVolumesView()
            }
        }
        recyclerView.adapter = adapter
        scrollToDurChapter(recyclerView, VideoPlay.durVolumeIndex)
    }

    private fun scrollToDurChapter(recyclerView: RecyclerView, index: Int) {
        val skipScroll = isEntryBinding
        val boundAdapter = recyclerView.adapter
        val position = if (recyclerView === binding.chapters && episodesReversed) {
            (recyclerView.adapter?.itemCount ?: 0) - 1 - index
        } else index
        recyclerView.postDelayed({
            if (recyclerView.adapter !== boundAdapter) return@postDelayed
            val adapter = recyclerView.adapter as? ChapterAdapter
            adapter?.updateSelectedPosition(position)
            // video-player-redesign：入口绑定期间不自动滚动（进入播放页不自动滚到底部）
            if (skipScroll || position !in 0 until (recyclerView.adapter?.itemCount ?: 0)) return@postDelayed
            // 横向布局（选集 chips）需先滚动 RecyclerView 自身使选中项可见
            recyclerView.smoothScrollToPosition(position)
            // 集数区已并入 intro_scroll 整体滚动（wrap_content + nestedScrollingEnabled=false），
            // RecyclerView 自身纵向滚动范围≈0，改为计算目标子项在滚动容器内的偏移并滚动父容器。
            val scrollContainer = findViewById<NestedScrollView>(R.id.intro_scroll)
            val targetChild = recyclerView.layoutManager?.findViewByPosition(position)
            if (scrollContainer != null && targetChild != null) {
                scrollContainer.smoothScrollTo(0, offsetInAncestor(targetChild, scrollContainer))
            }
        }, 200)
    }

    /**
     * 计算 [child] 相对于祖先 [ancestor] 的纵向偏移（逐级累加 top 直至命中祖先），
     * 供集数定位时滚动父容器使用（video-source-dual-track AD-04）。
     */
    private fun offsetInAncestor(child: View, ancestor: View): Int {
        var offset = 0
        var current: View? = child
        while (current != null && current !== ancestor) {
            offset += current.top
            current = current.parent as? View
        }
        return offset
    }

    private fun upView() {
        upEpisodesView()
        upVolumesView()
    }

    private fun upEpisodesView() {
        if (!VideoPlay.episodes.isNullOrEmpty()) {
            scrollToDurChapter(binding.chapters, VideoPlay.chapterInVolumeIndex)
        }
    }

    private fun upVolumesView() {
        if (!VideoPlay.volumes.isEmpty()) {
            scrollToDurChapter(binding.volumes, VideoPlay.durVolumeIndex)
        }
    }

    /** 全屏时播放器覆盖按钮加方框线，非全屏恢复透明背景，确保全屏时返回/更多按钮在任意画面可见 */
    private fun updateOverlayButtonBorder(fullScreen: Boolean) {
        val bgRes = if (fullScreen) R.drawable.bg_player_overlay_border else android.R.color.transparent
        binding.btnPlayerBack.setBackgroundResource(bgRes)
        binding.btnPlayerMore.setBackgroundResource(bgRes)
    }

    /**
     * 非全屏时为根布局顶部/底部应用系统栏（状态栏/导航栏）留白，
     * 使播放器与内容区落在系统栏下方，不覆盖顶部通知栏；全屏沉浸时清除留白。
     */
    private fun applyRootSystemBarInset(top: Int, bottom: Int) {
        val padTop = if (isFullScreen) 0 else top
        val padBottom = if (isFullScreen) 0 else bottom
        binding.root.setPadding(binding.root.paddingLeft, padTop, binding.root.paddingRight, padBottom)
    }

    internal fun toggleFullScreen() {
        if (isFullScreen) {
            exitFullScreen()
            return
        }
        val host = if (useViewPagerMode) currentFragment?.playerView ?: return else playerView
        updateTabDanmakuState()
        orientation = requestedOrientation
        fullscreenHost = host
        fullscreenFragment = if (useViewPagerMode) currentFragment else null
        pagerInputBeforeFullscreen = binding.viewPager.isUserInputEnabled
        binding.viewPager.isUserInputEnabled = false
        fullscreenFragment?.onFullScreenChanged(true)
        host.isNeedOrientationUtils = false
        host.setShowFullAnimation(false)
        host.setBackFromFullScreenListener { exitFullScreen() }
        isFullScreen = true
        if (host.startWindowFullscreen(this, false, false) == null) {
            onFullscreenRestored(host)
            return
        }
        toggleSystemBar(false)
        binding.root.requestApplyInsets()
        updateOverlayButtonBorder(true)
        binding.tabBar.gone()
        binding.contentFrame.gone()
        supportActionBar?.hide()
        requestedOrientation = if (VideoPlay.isPortraitVideo) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    internal fun currentPlaybackPlayer(): VideoPlayer? {
        val host = fullscreenHost ?: if (useViewPagerMode) currentFragment?.playerView else playerView
        return host?.getCurrentPlayer()
    }

    internal fun exitFullScreen() {
        val host = fullscreenHost ?: return
        if (fullscreenExitInProgress) return
        fullscreenExitInProgress = true
        // Restore GSY state synchronously before a caller can release the host.
        host.restoreFromWindowFullscreen()
        onFullscreenRestored(host)
    }

    internal fun onFullscreenRestored(host: VideoPlayer) {
        if (fullscreenHost !== host) return
        fullscreenHost = null
        isFullScreen = false
        fullscreenExitInProgress = false
        val fragment = fullscreenFragment
        fullscreenFragment = null
        binding.viewPager.isUserInputEnabled = pagerInputBeforeFullscreen
        fragment?.onFullScreenChanged(false)
        toggleSystemBar(true)
        updateOverlayButtonBorder(false)
        binding.tabBar.visible()
        binding.contentFrame.visible()
        supportActionBar?.show()
        requestedOrientation = orientation
        binding.root.requestApplyInsets()
        if (!useViewPagerMode) upView()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("SwitchIntDef")
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // video-player-theme-unify：配置变化兜底刷新播放器主题高亮
        applyVideoThemeColors()
        if (isFullScreen) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            // Fullscreen entry belongs to explicit controls; restored orientation may arrive later.
        }
    }

    /**
     * video-player-theme-unify：刷新所有播放器实例的 View 侧主题高亮。
     * 小屏（Fragment 持有）+ 大屏（lazy playerView）+ 全屏实例全量刷新。
     */
    private fun applyVideoThemeColors() {
        playerView.applyThemeColors()
        currentFragment?.playerView?.applyThemeColors()
        playerView.getFullWindowPlayer()?.applyThemeColors()
    }

    private fun setupPlayerView() {
        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val layoutParams = playerView.layoutParams
        layoutParams.width = screenWidth
        // Keep the merged page stable when the video's actual dimensions arrive.
        layoutParams.height = screenWidth * 9 / 16
        playerView.layoutParams = layoutParams
        playerView.isNeedOrientationUtils = false //关闭自带的屏幕方向控制
        // video-player-dual-layout W2-B1（用户反馈①）：全屏按钮固定在底部控制栏时间行右侧
        runCatching {
            playerView.fullscreenButton?.visibility = View.VISIBLE
        }
        playerView.fullscreenButton?.setOnClickListener { toggleFullScreen() }
        playerView.setBackFromFullScreenListener { exitFullScreen() }
        playerView.setVideoAllCallBack(object : GSYSampleCallBack() {
            @SuppressLint("SourceLockedOrientationActivity")
            override fun onPrepared(url: String?, vararg objects: Any?) {
                super.onPrepared(url, *objects)
                playerView.post {
                    val player = playerView.getCurrentPlayer()
                    if (VideoPlay.lockCurScreen &&  !player.getLockCurScreen()) {
                        player.lockTouchLogic()
                    }
                    // Actual dimensions determine fullscreen orientation only.
                    val videoWidth = playerView.currentVideoWidth
                    val videoHeight = playerView.currentVideoHeight
                    if (videoWidth > 0 && videoHeight > 0) {
                        val aspectRatio = videoHeight.toFloat() / videoWidth.toFloat()
                        val isPortraitVideo = if (aspectRatio > 1.2) true else false
                        VideoPlay.isPortraitVideo = isPortraitVideo
                        if (isFullScreen && isPortraitVideo) {
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT //提前进入了全屏，并且默认横屏了，纠正回来
                            return@post
                        }
                        // 合并布局（layoutModeOverride=1）不自动全屏，直接展示播放器+Tab+内容
                        if (VideoPlay.startFull && VideoPlay.autoPlay && !isFullScreen && layoutModeOverride != 1) {
                            toggleFullScreen()
                            return@post
                        }
                    }
                }
            }

            override fun onAutoComplete(url: String?, vararg objects: Any?) {
                super.onAutoComplete(url, *objects)
                // video-player-dual-layout K5：传统布局末集播完自动连播（R5 跨影片语义）
                // 书源：upDurIndex 末集自动切列表下一影片（无下一影片时内部 toast 边界提示）；
                // 订阅源集数模式：顺延下一集（有队列才推进）
                if (VideoPlay.book != null) {
                    VideoPlay.upDurIndex(+1, playerView.getCurrentPlayer())
                } else {
                    val episodes = VideoPlay.rssEpisodes
                    val next = VideoPlay.rssEpisodeIndex + 1
                    if (!episodes.isNullOrEmpty() && next < episodes.size) {
                        VideoPlay.rssEpisodeIndex = next
                        VideoPlay.playRssEpisode(playerView, episodes[next])
                        upRssEpisodesView()
                    }
                }
            }
        })
    }

    /**
     * L-D9 S5 改造：菜单已迁移至 Compose AppDropdownMenu，原 ActionBar 菜单体系（video_play.xml）
     * 及 onCompatCreateOptionsMenu/onPrepareOptionsMenu/onMenuOpened/onCompatOptionsItemSelected
     * 均已移除。收藏按钮状态改为 Compose 状态驱动（starVisible/starChecked）。
     */
    private fun upStarMenu() {
        val isStarred = VideoPlay.rssStar != null
        // AD-03：可见性单源化——订阅源视频模式恒可见（不再依赖「是否已有记录/收藏」，
        // 修复「首次进入顶栏永不显示收藏按钮」）；书源/单 URL 保持不可见。
        starVisible = VideoPlay.canFavoriteCurrent()
        starChecked = isStarred
        // 三处状态同步：沉浸式悬浮星标 + 传统布局动作区图标
        currentFragment?.updateStarState(isStarred)
        upLegacyStarState()
    }

    private var externalShelfBook: Book? = null

    fun canShelfExternalVideo(): Boolean =
        !intent.getStringExtra("pyPluginId").isNullOrBlank() &&
            !intent.getStringExtra("pyVideoItemId").isNullOrBlank()

    fun isPlayerFavorite(): Boolean = when {
        VideoPlay.book != null -> VideoPlay.inBookshelf
        canShelfExternalVideo() -> externalShelfBook?.let { it.type and BookType.notShelf == 0 } == true
        else -> VideoPlay.rssStar != null
    }

    fun showPlayerRoutes(player: io.legado.app.help.gsyVideo.VideoPlayer) {
        val routes = VideoPlay.rssRoutes.orEmpty()
        if (routes.isEmpty()) return
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.video_route_label)
            .setSingleChoiceItems(routes.map { it.name }.toTypedArray(), VideoPlay.rssRouteIndex) { dialog, index ->
                if (index != VideoPlay.rssRouteIndex) {
                    endCastForLocalSwitch()
                    if (VideoPlay.isNewRoutesMode()) VideoPlay.switchToRoute(index, player)
                    else VideoPlay.switchRssRoute(index)?.let { VideoPlay.playRssEpisode(player, it) }
                }
                dialog.dismiss()
            }.show()
    }

    fun onPlayerFavoriteClicked() {
        if (VideoPlay.book == null && canShelfExternalVideo()) {
            lifecycleScope.launch {
                try {
                    val saved = withContext(IO) {
                        val plugin = intent.getStringExtra("pyPluginId")!!
                        val item = intent.getStringExtra("pyVideoItemId")!!
                        val key = "video-source:" + android.net.Uri.encode(plugin) + ":" + android.net.Uri.encode(item)
                        val existing = io.legado.app.data.appDb.bookDao.getBook(key)
                        val entry = existing ?: Book(bookUrl = key, origin = plugin,
                            name = sourceDetail?.title ?: VideoPlay.showTitle ?: VideoPlay.videoTitle.orEmpty(),
                            author = plugin, type = BookType.video or BookType.notShelf,
                            coverUrl = sourceDetail?.pic, intro = sourceDetail?.desc)
                        entry.putVariable("videoSourceId", plugin)
                        entry.putVariable("videoItemId", item)
                        if (entry.type and BookType.notShelf != 0) entry.removeType(BookType.notShelf)
                        else entry.addType(BookType.notShelf)
                        entry.save()
                        entry
                    }
                    externalShelfBook = saved
                    upLegacyStarState()
                } catch (error: Exception) {
                    toastOnUi(error.localizedMessage ?: getString(R.string.error))
                }
            }
            return
        }
        val book = VideoPlay.book
        if (book != null) {
            val addToShelf = !VideoPlay.inBookshelf
            lifecycleScope.launch {
                try {
                    withContext(IO) {
                        if (addToShelf) book.removeType(BookType.notShelf)
                        else book.addType(BookType.notShelf)
                        book.save()
                    }
                    VideoPlay.inBookshelf = addToShelf
                    setResult(RESULT_OK)
                    upLegacyStarState()
                } catch (error: Exception) {
                    toastOnUi(error.localizedMessage ?: getString(R.string.error))
                }
            }
            return
        }
        onFragmentStarClicked()
    }

    /**
     * R3 阶段2：Fragment 收藏按钮点击委托
     *
     * 已收藏 → 弹出 RssFavoritesDialog 编辑
     * 未收藏 → 调用 viewModel.addFavorite 收藏
     */
    fun onFragmentStarClicked() {
        if (VideoPlay.rssStar != null) {
            viewModel.delFavorite()
        } else {
            viewModel.addFavorite {
                upLegacyStarState()
            }
        }
    }

    fun startFloatingWindow() {
        // add-dlna-cast REQ-08 / AD-07：**禁止第二路播放**。
        // 悬浮窗会让本地播放恢复，与正在投屏的那一路叠加 → 流量翻倍 + 声音重叠。
        // 因此先终止投屏会话（含向设备下发 Stop 与代理注销），再走本地播放。
        if (DlnaCastManager.isCastingActive()) {
            DlnaCastManager.stopByUser()
            toastOnUi(getString(R.string.dlna_stopped_local_paused))
        }
        exitFullScreen()
        val activePlayer = if (useViewPagerMode) {
            currentFragment?.playerView?.getCurrentPlayer() ?: return
        } else {
            playerView.getCurrentPlayer()
        }
        // 悬浮窗Bug修复：在启动服务之前先检查 overlay 权限
        // 之前在 VideoPlayService.onStartCommand() 中检查权限，
        // 发现没权限时 stopSelf() 导致服务立即销毁，悬浮窗压根没展示
        if (!Settings.canDrawOverlays(this)) {
            PermissionsCompat.Builder()
                .addPermissions(Permissions.SYSTEM_ALERT_WINDOW)
                .rationale(R.string.float_permission_rationale)
                .onGranted {
                    // 授权成功后重新启动悬浮窗
                    startFloatingWindow()
                }
                .request()
            return
        }
        VideoPlay.savePlayState(activePlayer)
        // 启动悬浮窗服务
        val intent = Intent(this, VideoPlayService::class.java).apply {
            putExtra("isNew", false)
            if (layoutModeOverride in 0..1) {
                putExtra(PreferKey.layoutModeOverride, layoutModeOverride)
            }
        }
        ContextCompat.startForegroundService(this, intent)
        activePlayer.needDestroy = false
        finish()
    }

    // ==================== R3 阶段5：VideoSettingsPanel 回调实现 ====================

    override fun onRouteChanged(episode: RssEpisode) {
        if (useViewPagerMode) {
            // ViewPager2 模式：重新播放新集
            val pv = currentFragment?.playerView ?: return
            VideoPlay.playRssEpisode(pv, episode)
            if (VideoPlay.rssArticles.isNullOrEmpty()) {
                // 集数模式：更新 adapter + 重置到第一页（旧逻辑）
                onRssRouteChangedForViewPager()
            } else {
                // 文章模式：线路切换不影响 ViewPager2（文章数量不变），只更新当前 Fragment 的集数选择器
                currentFragment?.updateEpisodeSelector()
            }
        } else {
            // Legacy 模式：走旧逻辑
            upRssRoutesView()
            VideoPlay.playRssEpisode(playerView, episode)
            upRssEpisodesView()
        }
    }

    override fun onFloatWindow() {
        startFloatingWindow()
    }

    override fun onEditSource() {
        VideoPlay.source?.let { s ->
            when (s) {
                is BookSource -> bookSourceEditResult.launch {
                    putExtra("sourceUrl", s.getKey())
                }
                is RssSource -> rssSourceEditResult.launch {
                    putExtra("sourceUrl", s.getKey())
                }
            }
        }
    }

    override fun onLog() {
        showDialogFragment<AppLogDialog>()
    }

    /**
     * video-player-dual-layout R7：设置面板（BottomSheet）内切换布局模式 → 容器重建续播（AD-05）
     *
     * F182（2026-09-21）：必须与「更多菜单 → 配置设置（SettingsDialog）」走**同一个**入口
     * `requestLayoutModeSwitch`——本页有两个布局切换入口（浮动⌘设置 BottomSheet / 溢出菜单弹框），
     * 只改一处会导致「一个入口有过渡反馈、另一个没有」的双入口不一致（首轮 s26 假失败真因）。
     */
    override fun onLayoutModeSelected(target: Int) {
        requestLayoutModeSwitch(target)
    }

    override fun observeLiveBus() {

        // video-player-theme-unify：主题切换不重建（recreateOnThemeChange=false），
        // 主动刷新播放器 View 侧主题高亮（进度条/缓冲/缩略图取 accentColor）
        observeEvent<String>(EventBus.RECREATE) {
            applyVideoThemeColors()
        }

        observeEvent<String>(EventBus.VIDEO_DANMAKU_READY) {
            // LogVar 弹幕异步就绪：刷新沉浸式悬浮层弹幕开关入口（本集有弹幕才展示）
            currentFragment?.updateDanmakuButtonState()
            updateTabDanmakuState()
        }

        observeEventSticky<String>(EventBus.VIDEO_SUB_TITLE) {
            // displayEpisodeTitle：书源无语义集名（"正片"/"全集完结"等）回退影片名，订阅源恒等
            val title = VideoPlay.displayEpisodeTitle(it)
            if (useViewPagerMode) {
                composeTitle = title
                // R3 阶段2：同步更新当前 Fragment 的视频标题
                currentFragment?.updateVideoTitle(title)
            } else {
                composeTitle = title
                // video-player-dual-layout W3（用户反馈④）：传统布局信息区随播放就绪刷新
                // （订阅源 title/image/description 分阶段到达：嗅探 setUp → VIDEO_SUB_TITLE，此时刷新信息区）
                if (VideoPlay.book == null) {
                    showRssLegacyInfo()
                    upNextFilmVisible()
                }
                updateTabDanmakuState()
            }
        }

        observeEvent<ArrayList<Int>>(EventBus.UP_VIDEO_INFO) {
            playerView.getCurrentPlayer().refreshEpisodeNavigation()
            currentFragment?.playerView?.getCurrentPlayer()?.refreshEpisodeNavigation()
            AppLog.put("VideoRoutesDiag UP_VIDEO_INFO: viewPager=$useViewPagerMode, articles=${VideoPlay.rssArticles?.size}, routes=${VideoPlay.rssRoutes?.size}, episodes=${VideoPlay.rssEpisodes?.size}, book=${if (VideoPlay.book != null) 1 else 0}")
            // video-live-favorite-fix AD-03：切文章/切线路/切集后收藏状态同步刷新
            // （保证上滑到下一篇直播后星标可见性与实心态立即正确，而非等到下次收藏动作）
            upStarMenu()
            if (useViewPagerMode) {
                // 文章列表模式：文章数量不变，只需更新当前 Fragment 的集数/线路选择器
                if (!VideoPlay.rssArticles.isNullOrEmpty()) {
                    currentFragment?.updateEpisodeSelector()
                    composeTitle = VideoPlay.videoTitle ?: ""
                    return@observeEvent
                }
                // 集数列表模式：增量更新 adapter 数量（避免 notifyDataSetChanged 重建首个 Fragment）
                val newCount = if (VideoPlay.book != null) 1
                    else (VideoPlay.rssEpisodes?.size ?: 1)
                val oldCount = videoPagerAdapter?.itemCount ?: 0
                if (newCount > oldCount) {
                    videoPagerAdapter?.notifyItemRangeInserted(oldCount, newCount - oldCount)
                } else if (newCount < oldCount) {
                    videoPagerAdapter?.notifyItemRangeRemoved(newCount, oldCount - newCount)
                }
                composeTitle = VideoPlay.displayEpisodeTitle(
                    VideoPlay.rssEpisodes?.getOrNull(VideoPlay.rssEpisodeIndex)?.title
                )
                // 集数模式下也更新选择器（集数列表可能变化）
                currentFragment?.updateEpisodeSelector()
                return@observeEvent
            }
            // Legacy 模式：现有逻辑不变
            it.forEach { value ->
                when (value) {
                    1 -> {
                        bindLegacyInfo()
                    }
                }
            }
        }

        // 阶段8 F9：分页加载完成通知，刷新 adapter
        observeEvent<Int>(EventBus.ARTICLES_LOADED) { addedCount ->
            // 修复 IndexOutOfBoundsException（崩溃 20260906 position=40）：
            // loadMoreArticles 先替换 rssArticles（N→N+M）再发事件，此时 itemCount 已是
            // 追加后的 N+M，直接用作 positionStart 属越界插入，导致 RecyclerView 内部
            // 计数膨胀到 N+2M 与真实 itemCount 脱钩，GapWorker 预取帧校验 position 时崩溃。
            // 正确做法：以真实数据反推插入起点（追加前基数 N = 当前总数 - 新增数）
            val adapter = videoPagerAdapter ?: return@observeEvent
            val positionStart = ((VideoPlay.rssArticles?.size ?: 0) - addedCount).coerceAtLeast(0)
            adapter.notifyItemRangeInserted(positionStart, addedCount)
        }

        // video-booksource-align-rss AD-02：书源列表切换影片完成——episodes 已整体切换（initSource 重建）
        // 显式激活链：setCurrentItem(0) 当 currentItem 已在 0 时不会触发 onPageSelected，
        // 必须显式 deactivate（复位 isActivated）→ activate（重新起播），不依赖页面回调
        observeEvent<Int>(EventBus.VIDEO_BOOK_UNIT_SWITCHED) {
            // 切换影片后推荐/换源列表需按新片名重新检索
            recommendLoaded = false
            resetSourceSwitchState()
            // video-player-dual-layout：传统布局无 Fragment——刷新信息区与「下一部」可见性（R5）
            if (!useViewPagerMode) {
                bindLegacyInfo()
                upNextFilmVisible()
                composeTitle = VideoPlay.displayEpisodeTitle(
                    VideoPlay.episodes?.getOrNull(VideoPlay.chapterInVolumeIndex)?.title
                )
                // 书源多线路直产修复（2026-09-14 用户真机铁证 17:30:21 段落：传统模式点「下一部」
                // 只刷新信息区未起播，播放器继续播旧章节，且 isLoading 悬挂致布局切换连锁异常）：
                // 切换影片完成后显式走 startLegacyPlayback 用 playerView 起播新章节（book 分支 startPlay）
                startLegacyPlayback()
                if (currentTab == 2) loadSourceSwitch()
                return@observeEvent
            }
            currentFragment?.deactivatePlayer()
            // 先归位到 0 再 notify：避免 notify 后 currentItem 仍指向已收缩数据之外的旧位置
            binding.viewPager.setCurrentItem(0, false)
            videoPagerAdapter?.notifyDataSetChanged()
            currentFragment = getVideoFragment(0)
            val fragment = currentFragment
            if (fragment?.playerView != null) {
                fragment.activatePlayer()
            }
            // 书源切换影片：initSource 已重建线路/集数（卷章映射/扁平回退并 postEvent UP_VIDEO_INFO），
            // 此处主动刷新左下角选择器（ViewPager2 复用 Fragment 不重建视图，静态控件需显式刷新；
            // 修复切换影片后选择器残留旧数据或不显示的问题）
            currentFragment?.updateEpisodeSelector()
            AppLog.put("VideoRoutesDiag BOOK_UNIT_SWITCHED: routes=${VideoPlay.rssRoutes?.size}, episodes=${VideoPlay.rssEpisodes?.size}, routeIdx=${VideoPlay.rssRouteIndex}, epIdx=${VideoPlay.rssEpisodeIndex}")
            // 标题单一权威：经 displayEpisodeTitle 归一（无语义集名回退影片名）
            composeTitle = VideoPlay.displayEpisodeTitle(
                VideoPlay.episodes?.getOrNull(VideoPlay.chapterInVolumeIndex)?.title
            )
            currentFragment?.updateVideoTitle(composeTitle)
            upView()
            if (currentTab == 2) loadSourceSwitch()
            // video-source-multiline-l0-preload AD-02：切换完成后步进预取新位置"前方一部"目录
            // （保证用户上滑后总滑向已预取的下一部；非书源 guard 跳过）
            VideoPlay.prefetchNextNeighbor()
        }

        observeEvent<String>(EventBus.VIDEO_PLAY_ERROR) {
            // R3 阶段5：同步更新设置面板的调试日志
            settingsPanel?.appendDebugLog(it)
            // W2 / REQ-13（AD-04）：**首线路失败自动换线** —— 播放器终端点已把错误大类写入
            // `VideoPlay.lastPlaybackErrorKind` 并完成会话记账（最多自动重试 2 次 + 冷却 60s）；
            // 此处是线路上下文唯一持有者（多线路列表 + 播放器实例），故换线动作必须落在这里。
            // 成功换线 ⇒ 不弹统一错误提示（用户可见：线路名 toast + 线路/集数列表刷新）。
            if (tryAutoSwitchRouteOnError(it)) return@observeEvent
            // video-sniff-403-and-rss-classic-fix Phase 2 (3.4)：WebView 降级 observe 已删除，
            // 统一走错误对话框"重试/系统浏览器"承接
            showVideoPlayErrorDialog(it)
        }

    }

    /**
     * W2 / REQ-13（AD-04）：播放失败时的**线路级自愈**（换下一条线路），用户可见。
     *
     * 判据（design 3.1 验收 + AD-04，裁决收敛在 `PlaybackErrorPolicy.decideRouteSelfHeal`）：
     * - SELF_HEAL / DEGRADE ⇒ 可换线；ABORT（解码/DRM/未知等**不可自愈类**）⇒ **不换线**，走错误提示；
     * - 无多线路（单线路源）或会话预算耗尽（冷却中）⇒ 不换线；
     * - 换线目标 = 当前线路 +1（末条回卷到首条），与线路选择器语义一致。
     *
     * @param errorInfo 统一错误提示文本（仅用于 WARN 日志长度，不回显内容）
     * @return true = 已换线接管（调用方不再弹错误对话框）
     */
    private fun tryAutoSwitchRouteOnError(errorInfo: String): Boolean {
        val routes = VideoPlay.rssRoutes
        if (routes.isNullOrEmpty()) return false
        // 裁决收敛在 PlaybackErrorPolicy（纯函数，JVM 单测锁定）：不可自愈类/预算耗尽/单线路 ⇒ 不换线
        val decision = PlaybackErrorPolicy.decideRouteSelfHeal(
            kind = VideoPlay.lastPlaybackErrorKind,
            routeCount = routes.size,
            currentIndex = VideoPlay.rssRouteIndex,
            session = VideoPlay.routeSelfHealSession
        )
        if (!decision.allowed) {
            AppLog.putInfo(
                "VideoRouteSelfHeal: 跳过换线, kind=${VideoPlay.lastPlaybackErrorKind}, " +
                    "action=${decision.action}, attempts=${decision.attempts}/" +
                    "${PlaybackErrorPolicy.MAX_ATTEMPTS}, cooling=${decision.coolingDown}, " +
                    "routes=${routes.size}, errLen=${errorInfo.length}"
            )
            return false
        }
        val to = decision.targetIndex
        AppLog.putInfo(
            "VideoRouteSelfHeal: 换线 ${VideoPlay.rssRouteIndex}→$to, " +
                "kind=${VideoPlay.lastPlaybackErrorKind}, action=${decision.action}, " +
                "attempts=${decision.attempts}/${PlaybackErrorPolicy.MAX_ATTEMPTS}"
        )
        val switched = runCatching {
            if (VideoPlay.isNewRoutesMode()) {
                // 新模式：异步按需采集（与线路选择器同一入口）
                VideoPlay.switchToRoute(to, playerView)
                upRssRoutesView()
                true
            } else {
                // 旧模式：内存切换（与线路选择器同一入口）
                val episode = VideoPlay.switchRssRoute(to)
                if (episode != null) {
                    upRssRoutesView()
                    VideoPlay.playRssEpisode(playerView, episode)
                    upRssEpisodesView()
                    true
                } else {
                    false
                }
            }
        }.getOrDefault(false)
        if (!switched) return false
        endCastForLocalSwitch()
        toastOnUi(getString(R.string.video_route_self_heal_toast, routes[to].name))
        return true
    }

    /**
     * P0-1.4 / Phase 2 (3.4+3.7) 收敛: 显示视频播放错误对话框（F2 决策日志保留）
     *
     * video-sniff-403-and-rss-classic-fix Phase 2：WebView 播放器已删除，
     * 失败承接收敛为三通道——①tryNextFallback 降级链+BUFFERING 超时自愈（独立于 UI）；
     * ②本对话框"重试"（retryExoPlayback）；③"系统浏览器"（最终兜底）。
     *
     * playerType 设置语义同步收敛：仅剩 自动(0)/内置播放器(1)，原 WebView(2) 存量值
     * 由 VideoPlay.playerType 一次性迁移落 1（F-06/R-P2-2）。
     *
     * F2 决策日志：每个决策转换点记录 AppLog.put（永久日志）
     * 防重复弹窗：若已有对话框显示中则跳过。
     */
    private fun showVideoPlayErrorDialog(errorInfo: String) {
        if (errorDialog?.isShowing == true) return
        // 无播放地址则不弹窗（仅记录日志）
        val url = VideoPlay.videoUrl ?: return
        val title = VideoPlay.videoTitle ?: ""
        // AD-03: 接入 ErrorMapper 获取用户友好错误提示
        val userError = ErrorMapper.map(errorInfo)
        errorDialog = alert(title = getString(userError.titleResId), message = getString(userError.messageResId)) {
            positiveButton(getString(R.string.retry)) {
                // F2 决策日志：用户手动重试
                AppLog.put("降级决策: ExoPlayer 重试(user choice), title=$title")
                retryCurrentPlayback()
            }
            negativeButton(getString(R.string.open_in_browser)) {
                // F2 决策日志：用户选择系统浏览器（系统浏览器天然具备完整 Cookie/JS 环境，
                // 能力等价覆盖原 WebView 播放页且无维护成本）
                AppLog.put("降级决策: ExoPlayer→系统浏览器(user choice), title=$title, urlLen=${url.length}")
                openInSystemBrowser(url)
            }
        }
    }

    /**
     * F1 Level 4: 用系统浏览器打开视频 URL（最终兜底方案）
     *
     * 适用场景：ExoPlayer 播放失败时，交给系统浏览器处理（原 WebView 播放器已删除，见 showVideoPlayErrorDialog 三通道收敛说明）。
     * 注意：系统浏览器不支持自定义 Headers，仅适用于无需防盗链的直链（mp4 等）。
     */
    private fun openInSystemBrowser(url: String) {
        try {
            // P1-B 修复：本地文件不调用系统浏览器（系统浏览器无法播放 .mpd/.m3u8 清单，且 file:// 触发 FileUriExposedException）
            if (url.startsWith("file://")) {
                AppLog.put("系统浏览器不支持本地清单文件: urlLen=${url.length}")
                return
            }
            val intent = Intent(Intent.ACTION_VIEW, url.toUri())
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            AppLog.put("系统浏览器打开失败: urlLen=${url.length}", e)
        }
    }

    private fun retryCurrentPlayback() {
        currentFragment?.retryExoPlayback()
    }

    // video-sniff-403-and-rss-classic-fix Phase 2 (3.4)：switchCurrentToWebView 已删除
    // （WebView 播放器移除，失败承接见 showVideoPlayErrorDialog 三通道注释）

    override fun finish() {
        val book = VideoPlay.book ?: run {
            // 订阅源模式：保存位置记忆 + 清理缓存和文章列表防止内存泄漏
            // 阶段8 F11：保存退出时正在看的文章 link，供 RssArticlesFragment.onResume 滚动定位
            VideoPlay.lastPlayedArticleLink = VideoPlay.rssArticles?.getOrNull(VideoPlay.rssArticleIndex)?.link
            // 阶段8 F10：清理预缓冲缓存
            VideoPlay.clearPreloadCache()
            // 阶段8 F9：清理分页加载上下文
            VideoPlay.rssSortName = null
            VideoPlay.rssSortUrl = null
            VideoPlay.rssNextPageUrl = null
            VideoPlay.rssArticlePage = 1
            VideoPlay.rssArticlesHasMore = true
            VideoPlay.isLoadingMoreArticles = false
            VideoPlay.rssArticles = null
            VideoPlay.rssArticleIndex = 0
            return super.finish()
        }
        if (VideoPlay.inBookshelf) {
            callBackBookEnd()
            return super.finish()
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            showComposeConfirmDialog(
                title = getString(R.string.add_to_bookshelf),
                message = getString(R.string.check_add_bookshelf, book.name),
                positiveText = getString(android.R.string.ok),
                negativeText = getString(android.R.string.no),
                onPositive = {
                    val book = VideoPlay.book
                    book?.removeType(BookType.notShelf)
                    lifecycleScope.launch(IO) {
                        book?.save()
                        withContext(Main) {
                            VideoPlay.inBookshelf = true
                            setResult(RESULT_OK)
                        }
                    }
                },
                onNegative = {
                    callBackBookEnd()
                    viewModel.removeFromBookshelf { super.finish() }
                }
            )
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, VideoPlay.source as BookSource?, VideoPlay.book, VideoPlay.chapter)
    }

    override fun updateFavorite(title: String?, group: String?) {
        viewModel.updateFavorite(title, group)
    }

    override fun deleteFavorite() {
        viewModel.delFavorite()
    }

    override fun onStart() {
        super.onStart()
        if (initGetter) {
            glideImageGetter.start()
        }
    }

    @SuppressLint("InlinedApi")
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // 画中画：仅 Android 8+ 且正在播放时进入
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val currentPlayer = if (useViewPagerMode) {
                    currentFragment?.playerView?.getCurrentPlayer()
                } else {
                    playerView.getCurrentPlayer()
                }
                if (currentPlayer?.currentState == GSYVideoView.CURRENT_STATE_PLAYING) {
                    val params = android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(android.util.Rational(16, 9))
                        .build()
                    enterPictureInPictureMode(params)
                }
            } catch (e: Exception) {
                io.legado.app.constant.AppLog.put("VideoPlayerActivity: enterPiP", e)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // T2.12: Activity 切到后台时暂停视频播放（解决 Bug-26：onStop 后视频仍播放导致资源泄漏+音频泄漏）
        // 注：deactivatePlayer 内部会判断 isActivated，仅在活跃时暂停
        currentFragment?.deactivatePlayer()
        if (initGetter) {
            glideImageGetter.stop()
        }
    }

    override fun onDestroy() {
        exitFullScreen()
        // PngStripDataSourceFactory 门控复位，保持默认透传
        PngStripDataSourceFactory.PngStripDataSource.enabled = false
        // app-stability-round2 P2-2: 先取消抓取协程（含嗅探 WebView），再释放播放器资源
        // 根因：原顺序 destroyWeb 先执行、stopLoading 后置，嗅探协程取消时序混乱，且 runCatching 误捕获 CancellationException
        // 修复：stopLoading 提前到最前，协程取消后 BackstageWebView.invokeOnCancellation 主动销毁嗅探 WebView
        VideoPlay.stopLoading()
        destroyWeb()
        super.onDestroy()
        // P0-1.4: 清理错误对话框，防止窗口泄漏
        errorDialog?.dismiss()
        errorDialog = null
        if (initGetter) {
            glideImageGetter.clear()
        }
        VideoPlay.saveRead()
        // R3: ViewPager2 模式下旧 playerView 未使用，Fragment 自行管理释放
        if (!useViewPagerMode) {
            playerView.getCurrentPlayer().release()
        }
        // T5.1: Activity 销毁时清空播放器实例池（池生命周期=Activity 生命周期，
        // 避免 App 后台时池内实例占用解码器/缓冲区资源）
        io.legado.app.help.exoplayer.PlayerInstancePool.clear()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // rss-unified-search: 清理换源 Holder，避免内存泄漏与跨文章串数据
        RssSearchSourceHolder.clear()
        // video-playlist-continuity 铁律3：清理播放列表 Holder（防残留列表导致后续单影片错误续播）
        VideoPlaylistHolder.clear()
        VideoPlaybackQueue.clear()
    }

    private fun destroyWeb() {
        pooledWebView?.let { WebViewPool.release(it) }
        pooledWebView = null
    }
}
