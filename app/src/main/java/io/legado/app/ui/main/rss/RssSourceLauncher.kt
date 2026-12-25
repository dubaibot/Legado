package io.legado.app.ui.main.rss

import android.content.Context
import com.script.rhino.runScriptWithContext
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.rss.article.RssSortActivity
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** 经典订阅源的统一解析与打开入口，供订阅 Tab 与发现页共用 */
object RssSourceLauncher {

    fun openByUrl(context: Context, scope: CoroutineScope, sourceUrl: String) {
        scope.launch {
            val source = withContext(IO) { appDb.rssSourceDao.getByKey(sourceUrl) }
            if (source == null) {
                context.toastOnUi("订阅源不存在，请刷新后重试")
                return@launch
            }
            open(context, scope, source)
        }
    }

    fun open(context: Context, scope: CoroutineScope, rssSource: RssSource) {
        scope.launch {
            runCatching {
                withTimeout(10000) {
                    if (rssSource.singleUrl) {
                        resolveSingleUrl(rssSource) to null
                    } else {
                        null to resolveStartHtml(rssSource)
                    }
                }
            }.onSuccess { (singleUrl, startHtml) ->
                when {
                    singleUrl != null -> {
                        if (singleUrl.startsWith("http", true)) {
                            ReadRssActivity.start(
                                context, true, rssSource.sourceUrl, rssSource.sourceName, singleUrl
                            )
                        } else {
                            context.openUrl(singleUrl)
                        }
                    }
                    !startHtml.isNullOrBlank() -> {
                        ReadRssActivity.start(
                            context, true, rssSource.sourceUrl, rssSource.sourceName,
                            startHtml = startHtml
                        )
                    }
                    else -> context.startActivity<RssSortActivity> {
                        putExtra("sourceUrl", rssSource.sourceUrl)
                    }
                }
            }.onFailure {
                context.toastOnUi(it.localizedMessage)
            }
        }
    }

    /** 与原 RssViewModel.getSingleUrl() 解析规则完全一致 */
    suspend fun resolveSingleUrl(rssSource: RssSource): String {
        var sortUrl = rssSource.sortUrl
        if (!sortUrl.isNullOrBlank()) {
            if (sortUrl.startsWith("<js>", false) || sortUrl.startsWith("@js:", false)) {
                val jsStr = if (sortUrl.startsWith("@")) {
                    sortUrl.substring(4)
                } else {
                    sortUrl.substring(4, sortUrl.lastIndexOf("<"))
                }
                val result = runScriptWithContext { rssSource.evalJS(jsStr)?.toString() }
                if (!result.isNullOrBlank()) sortUrl = result
            }
            return if (sortUrl.contains("::")) sortUrl.split("::")[1] else sortUrl
        }
        return rssSource.sourceUrl
    }

    /** 与原 RssViewModel.launchRssWithHtml() 解析规则完全一致 */
    suspend fun resolveStartHtml(rssSource: RssSource): String? {
        val startHtml = rssSource.startHtml ?: return null
        return when {
            startHtml.startsWith("@js:") -> runScriptWithContext {
                rssSource.evalJS(startHtml.substring(4)).toString()
            }
            startHtml.startsWith("<js>") -> runScriptWithContext {
                rssSource.evalJS(startHtml.substring(4, startHtml.lastIndexOf("<"))).toString()
            }
            else -> startHtml
        }
    }
}
