package io.legado.app.ui.main.discovery.explore

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.mutableStateMapOf
import com.script.rhino.runScriptWithContext
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.help.source.exploreInfoMapList
import io.legado.app.help.source.obtainExploreInfoMap
import io.legado.app.ui.login.SourceLoginJsExtensions
import io.legado.app.utils.InfoMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 发现页书源分类设置项（select/text/toggle/button）的控制器。
 *
 * 负责执行书源 JS、维护 infoMap 版本并在脚本改写 infoMap 后触发刷新，
 * 以及页面销毁前把待保存的 infoMap 统一落盘。
 */
class DiscoverExploreKindsController(
    private val activity: AppCompatActivity?,
    private val scope: CoroutineScope,
    private val onRefreshRequested: (String) -> Unit,
) {
    private val sources = HashMap<String, BookSource?>()
    private val jsExtensions = HashMap<String, SourceLoginJsExtensions>()
    private val jsExtensionCallbacks = HashMap<String, SourceLoginJsExtensions.Callback>()
    private val infoMapVersions = mutableStateMapOf<String, Int>()

    fun infoMap(sourceUrl: String): InfoMap = obtainExploreInfoMap(sourceUrl)

    fun infoMapVersion(sourceUrl: String): Int = infoMapVersions[sourceUrl] ?: 0

    fun setInfoMapValue(sourceUrl: String, key: String, value: String) {
        infoMap(sourceUrl)[key] = value
        markInfoMapChanged(sourceUrl)
    }

    private fun markInfoMapChanged(sourceUrl: String) {
        infoMapVersions[sourceUrl] = (infoMapVersions[sourceUrl] ?: 0) + 1
    }

    suspend fun evalName(sourceUrl: String, jsStr: String): Result<String?> {
        val source = bookSource(sourceUrl) ?: return Result.success(null)
        return withContext(IO) {
            runCatching {
                runScriptWithContext {
                    source.evalJS(jsStr) {
                        put("infoMap", infoMap(sourceUrl))
                    }.toString()
                }
            }.onFailure {
                AppLog.put(source.getTag() + " exploreUi err:" + (it.localizedMessage ?: it.toString()), it)
            }
        }
    }

    fun evalAction(sourceUrl: String, jsStr: String, name: String) {
        scope.launch(IO) {
            val source = bookSource(sourceUrl) ?: return@launch
            try {
                val java = sourceJsExtensions(sourceUrl)
                val infoMap = infoMap(sourceUrl)
                runScriptWithContext {
                    source.evalJS(jsStr) {
                        put("java", java)
                        put("infoMap", infoMap)
                    }
                }
            } catch (e: Exception) {
                AppLog.put("ExploreUI Button $name JavaScript error", e)
            } finally {
                markInfoMapChanged(sourceUrl)
            }
        }
    }

    private suspend fun bookSource(sourceUrl: String): BookSource? {
        sources[sourceUrl]?.let { return it }
        val source = withContext(IO) { appDb.bookSourceDao.getBookSource(sourceUrl) }
        sources[sourceUrl] = source
        return source
    }

    private suspend fun sourceJsExtensions(sourceUrl: String): SourceLoginJsExtensions {
        jsExtensions[sourceUrl]?.let { return it }
        val source = bookSource(sourceUrl)
        val callback = object : SourceLoginJsExtensions.Callback {
            override fun upUiData(data: Map<String, Any?>?) = Unit

            override fun reUiView(deltaUp: Boolean) {
                onRefreshRequested(sourceUrl)
            }
        }
        jsExtensionCallbacks[sourceUrl] = callback
        val extensions = SourceLoginJsExtensions(activity, source, callback = callback)
        jsExtensions[sourceUrl] = extensions
        return extensions
    }

    fun saveInfoMaps() {
        exploreInfoMapList.snapshot()
            .filter { (_, infoMap) -> infoMap.needSave }
            .forEach { (_, infoMap) -> infoMap.saveNow() }
    }
}
