/**
 * 首页组件槽
 *
 * 文件作用：根据组件是否存在自定义 HTML/CSS/JS 文件，决定渲染沙箱 WebView 还是原生 Compose 组件。
 * 渲染失败时自动回退到原生组件。
 */
package io.legado.app.ui.main.homepage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.legado.app.data.entities.SearchBook

const val HOMEPAGE_WIDGET_GUIDE_URL = "https://ae58ac68819463369.app.workbuddy.host/"

@Composable
fun HomepageWidgetSlot(
    widgetId: String,
    files: HomepageWidgetFiles,
    revision: Int,
    contextJson: String,
    onOpenBook: (SearchBook) -> Unit,
    onOpenSource: (String, String) -> Unit,
    onOpenShelf: () -> Unit,
    onOpenHistory: () -> Unit,
    onRefresh: () -> Unit,
    onToast: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
    nativeContent: @Composable () -> Unit,
) {
    var renderFailed by remember(widgetId, revision) { mutableStateOf(false) }
    if (files.hasCustomFiles && !renderFailed) {
        CustomWidgetView(
            widgetId = widgetId,
            files = files,
            revision = revision,
            contextJson = contextJson,
            fallbackOnError = true,
            onOpenBook = onOpenBook,
            onOpenSource = onOpenSource,
            onOpenShelf = onOpenShelf,
            onOpenHistory = onOpenHistory,
            onRefresh = onRefresh,
            onToast = onToast,
            onError = onError,
            onRenderFailed = { renderFailed = true },
            modifier = modifier,
        )
    } else {
        nativeContent()
    }
}
