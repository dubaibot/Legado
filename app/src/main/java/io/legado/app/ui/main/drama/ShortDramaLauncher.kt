package io.legado.app.ui.main.drama

import android.app.Activity
import io.legado.app.constant.BookType
import io.legado.app.constant.PreferKey
import io.legado.app.constant.SourceType
import io.legado.app.data.appDb
import io.legado.app.data.drama.DramaCandidate
import io.legado.app.data.drama.DramaSourceKind
import io.legado.app.data.drama.ShortDramaPlaybackResolver
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.utils.GSON
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 短剧播放入口：按源类别选择合适的既有播放链路，避免自建播放器。
 *
 * - PY / TVBOX：传 `pyPluginId` + `pyVideoItemId`，由播放页完成 detail/play 与集数列表
 * - 订阅源：先补 `VideoPlay` 的文章上下文，再以 `sourceType=rss` 打开
 * - 书源：缓存 searchBook 后进书籍详情页，由详情页带完整上下文进入播放
 */
object ShortDramaLauncher {

    suspend fun open(activity: Activity, candidate: DramaCandidate) {
        when (candidate.source.kind) {
            DramaSourceKind.RSS -> openRss(activity, candidate)
            DramaSourceKind.BOOK, DramaSourceKind.PUSH -> openBook(activity, candidate)
            DramaSourceKind.PY, DramaSourceKind.TVBOX -> openVideoSource(activity, candidate)
        }
    }

    private suspend fun openRss(activity: Activity, candidate: DramaCandidate) {
        val article = withContext(Dispatchers.IO) {
            appDb.rssArticleDao.getByLink(candidate.source.key, candidate.pageUrl)
        } ?: RssArticle(
            origin = candidate.source.key,
            title = candidate.title,
            link = candidate.pageUrl,
            image = candidate.cover,
        )
        ReadRss.prepareVideoPlayContext(article, null)
        activity.startActivity<VideoPlayerActivity> {
            putExtra("sourceKey", candidate.source.key)
            putExtra("sourceType", SourceType.rss)
            putExtra("record", candidate.pageUrl)
            putExtra("videoTitle", candidate.title)
            putExtra(PreferKey.layoutModeOverride, 0)
        }
    }

    /**
     * 书源条目先落一条 searchBooks 缓存，再直达原生播放页。
     *
     * 短剧书不在书架、也不在搜索结果里，直接打开播放页会因拿不到书源上下文而提示“未找到源”。
     * 落缓存后 VideoPlay.initSource 会经 searchBookDao 回退拿到书，再以 bookUrl 拉目录播放。
     *
     * 兜底：仅当书源在库中可达（bookSourceDao 能查到）才直达，否则回落详情页。
     * initSource 用 bookSourceDao.getBookSource(book.origin) 解析源，虚拟推送 key 查不到会直接 finish，
     * startActivity 成功不等于播放成功，兜底不能省。
     */
    private suspend fun openBook(activity: Activity, candidate: DramaCandidate) {
        val bookUrl = candidate.pageUrl
        if (bookUrl.isBlank()) return
        withContext(Dispatchers.IO) {
            if (appDb.searchBookDao.getSearchBook(bookUrl) == null) {
                runCatching {
                    appDb.searchBookDao.insert(
                        SearchBook(
                            bookUrl = bookUrl,
                            origin = candidate.source.key,
                            originName = candidate.source.name,
                            type = BookType.video,
                            name = candidate.title,
                            author = candidate.author,
                            coverUrl = candidate.cover.takeIf { it.isNotBlank() },
                        )
                    )
                }
            }
        }
        // 预检：书源在库中可达才直达播放页（与 initSource 同源查询，无副作用，避免虚拟 key 直达后白屏）
        val sourceReachable = withContext(Dispatchers.IO) {
            runCatching { appDb.bookSourceDao.getBookSource(candidate.source.key) != null }
                .getOrDefault(false)
        }
        val opened = sourceReachable && runCatching {
            // 方案A：跳过详情页直达原生播放页，沉浸竖滑布局
            activity.startActivity<VideoPlayerActivity> {
                putExtra("bookUrl", bookUrl)
                putExtra("sourceKey", candidate.source.key)
                putExtra("sourceType", SourceType.book)          // 0
                putExtra("videoTitle", candidate.title)
                putExtra("inBookshelf", false)                   // 临时书，由 initSource 纠正
                putExtra(PreferKey.layoutModeOverride, 0)        // 0=沉浸 ViewPager；1=传统合并
            }
            true
        }.getOrDefault(false)
        if (!opened) {
            activity.startActivity<BookInfoActivity> {
                putExtra("bookUrl", bookUrl)
                putExtra("name", candidate.title)
                putExtra("author", candidate.author)
            }
        }
    }

    private suspend fun openVideoSource(activity: Activity, candidate: DramaCandidate) {
        // 少数源的条目只有播放页地址、没有稳定条目 id：先解析出直链，再交给播放页
        if (candidate.itemId.isBlank()) {
            val playable = ShortDramaPlaybackResolver.resolve(candidate)
            if (playable != null && playable.url.isNotBlank()) {
                // AnalyzeUrl restores these headers before setting up the player.
                val videoUrl = if (playable.headers.isEmpty()) playable.url else
                    playable.url + "," + GSON.toJson(mapOf("headers" to playable.headers))
                activity.startActivity<VideoPlayerActivity> {
                    putExtra("videoUrl", videoUrl)
                    putExtra("videoTitle", candidate.title)
                    putExtra(PreferKey.layoutModeOverride, 0)
                }
                return
            }
        }
        activity.startActivity<VideoPlayerActivity> {
            putExtra("pyPluginId", candidate.source.key)
            putExtra("pyVideoItemId", candidate.itemId.ifBlank { candidate.pageUrl })
            putExtra("videoTitle", candidate.title)
            putExtra(PreferKey.layoutModeOverride, 0)
        }
    }
}
