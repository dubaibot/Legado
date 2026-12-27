package io.legado.app.ui.main.rss

import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import com.script.rhino.runScriptWithContext
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.rss.article.RssSortActivity
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 经典订阅源的统一解析与打开入口，供订阅 Tab 与发现页共用 */
object RssSourceLauncher {

    fun openByUrl(
        context: Context,
        scope: CoroutineScope,
        sourceUrl: String,
        launcher: ActivityResultLauncher<Intent>? = null,
        fromDiscover: Boolean = false,
    ) {
        scope.launch {
            val source = withContext(IO) { appDb.rssSourceDao.getByKey(sourceUrl) }
            if (source == null) {
                context.toastOnUi("订阅源不存在，请刷新后重试")
                return@launch
            }
            openResolved(context, source, launcher, fromDiscover)
        }
    }

    fun open(context: Context, scope: CoroutineScope, rssSource: RssSource) {
        scope.launch {
            openResolved(context, rssSource, null, false)
        }
    }

    private suspend fun openResolved(
        context: Context,
        rssSource: RssSource,
        launcher: ActivityResultLauncher<Intent>?,
        fromDiscover: Boolean,
    ) {
        val resolved: Result<Pair<String?, String?>?> = runCatching {
            withContext(IO) {
                withTimeoutOrNull(10000) {
                    if (rssSource.singleUrl) {
                        resolveSingleUrl(rssSource) to null
                    } else {
                        null to resolveStartHtml(rssSource)
                    }
                }
            }
        }
        resolved.onSuccess { result ->
            if (result == null) {
                context.toastOnUi("解析订阅源超时，请重试")
                return
            }
            val (singleUrl, startHtml) = result
            val mainActivity = findMainActivity(context)
            fun launch(intent: Intent) {
                if (launcher != null) launcher.launch(intent) else context.startActivity(intent)
            }
            fun openInDiscover(): Boolean {
                // startHtml / singleUrl 订阅源统一由发现页内嵌承载，使用发现顶栏，
                // 不再另起传统订阅正文 Activity，避免顶栏割裂、白屏与返回栈混乱。
                if (mainActivity == null) return false
                mainActivity.openRssSourceInDiscover(rssSource.sourceUrl)
                return true
            }
            when {
                singleUrl != null -> {
                    if (singleUrl.startsWith("http", true)) {
                        if (!openInDiscover()) {
                            launch(ReadRssActivity.buildIntent(
                                context, true, rssSource.sourceUrl, rssSource.sourceName, singleUrl,
                                fromDiscover = fromDiscover,
                            ))
                        }
                    } else {
                        context.openUrl(singleUrl)
                    }
                }
                !startHtml.isNullOrBlank() -> {
                    if (!openInDiscover()) {
                        launch(ReadRssActivity.buildIntent(
                            context, true, rssSource.sourceUrl, rssSource.sourceName,
                            startHtml = startHtml, fromDiscover = fromDiscover,
                        ))
                    }
                }
                else -> launch(Intent(context, RssSortActivity::class.java).apply {
                    putExtra("sourceUrl", rssSource.sourceUrl)
                    putExtra("fromDiscover", fromDiscover)
                })
            }
        }.onFailure {
            val message = it.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
            context.toastOnUi(message ?: "订阅源解析失败")
        }
    }

    private fun findMainActivity(context: Context): MainActivity? {
        var current: Context? = context
        while (current != null) {
            if (current is MainActivity) return current
            current = (current as? android.content.ContextWrapper)?.baseContext
        }
        return null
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
