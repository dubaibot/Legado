/**
 * 首页组件槽
 *
 * 文件作用：根据组件是否存在自定义 HTML/CSS/JS 文件，决定渲染沙箱 WebView 还是原生 Compose 组件。
 * 渲染失败时自动回退到原生组件。
 */
package io.legado.app.ui.main.homepage

import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.showDialogFragment

private const val HOMEPAGE_WIDGET_GUIDE_ASSET = "web/help/md/homepageWidgetGuide.md"

/** 内置首页组件说明文档：读取 assets 中的 Markdown 并在应用内文本阅读弹窗展示 */
fun showHomepageWidgetGuide(context: Context) {
    val activity = context as? AppCompatActivity ?: return
    val content = runCatching {
        context.assets.open(HOMEPAGE_WIDGET_GUIDE_ASSET)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
    }.getOrNull().orEmpty()
    if (content.isBlank()) {
        Toast.makeText(context, "说明文档读取失败", Toast.LENGTH_SHORT).show()
        return
    }
    activity.showDialogFragment(
        TextDialog(
            title = "首页组件说明文档",
            content = content,
            mode = TextDialog.Mode.MD,
        ),
    )
}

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
    onBackInterceptorChange: (Boolean) -> Unit = {},
    onRegisterBackConsumer: (() -> Boolean) -> Unit = {},
    onUnregisterBackConsumer: () -> Unit = {},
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
            onBackInterceptorChange = onBackInterceptorChange,
            onRegisterBackConsumer = onRegisterBackConsumer,
            onUnregisterBackConsumer = onUnregisterBackConsumer,
            modifier = modifier,
        )
    } else {
        nativeContent()
    }
}
