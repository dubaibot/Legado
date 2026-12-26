package io.legado.app.ui.main.homepage

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.base.BaseComposeActivity
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.utils.ColorUtils
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.search.SearchHotViewModel

/**
 * 首页组件编辑独立页：承载「我的书架 / 快捷入口 / 推荐榜单」组件编辑与预览，通过 [EXTRA_WIDGET_ID] 指定初始组件。
 */
class HomepageWidgetEditorActivity : BaseComposeActivity() {
    private val homepageViewModel: HomepageViewModel by viewModels()
    private val hotViewModel: SearchHotViewModel by viewModels()

    private val widgetId: String by lazy {
        intent.getStringExtra(EXTRA_WIDGET_ID)
            ?.takeIf { id -> HomepageWidgetStore.allWidgets.any { it.id == id } }
            ?: DEFAULT_WIDGET_ID
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    override fun onResume() {
        super.onResume()
        val contentBg = backgroundColor
        window.statusBarColor = contentBg
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = ColorUtils.isColorLight(contentBg)
    }

    @Composable
    override fun ComposeContent() {
        val context = LocalContext.current
        val uiState by homepageViewModel.uiState.collectAsStateWithLifecycle()
        val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
        val configuration = LocalConfiguration.current
        val density = LocalDensity.current
        val quickSourceRevision = HomepageQuickSourceStore.revision
        val quickSources = remember(quickSourceRevision) {
            HomepageQuickSourceStore.load(context)
        }
        val shelfBooks = remember(uiState.shelfBooks) {
            uiState.shelfBooks.map { it.book }
        }
        val recentBooks = remember(uiState.recentBooks) {
            uiState.recentBooks.map { it.book }
        }
        val widgetTheme = HomepageWidgetTheme(
            isNight = AppConfig.isNightTheme,
            primary = colorScheme.primary,
            onPrimary = colorScheme.onPrimary,
            background = colorScheme.background,
            surface = colorScheme.surface,
            onSurface = colorScheme.onSurface,
            onSurfaceVariant = colorScheme.onSurfaceVariant,
            surfaceVariant = colorScheme.surfaceVariant,
        )
        val widgetLayout = HomepageWidgetLayout(
            widthDp = configuration.screenWidthDp,
            screenWidthDp = configuration.screenWidthDp,
            fontScale = density.fontScale,
            isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
        )
        val initialWidget = remember(widgetId) {
            HomepageWidgetStore.allWidgets.firstOrNull { it.id == widgetId }
                ?: HomepageWidgetStore.allWidgets.first()
        }
        HomepageWidgetEditorScreen(
            initialWidget = initialWidget,
            buildContextJson = { widget, meta ->
                HomepageWidgetContextBuilder.buildJson(
                    widgetId = widget.id,
                    meta = meta,
                    shelfBooks = shelfBooks,
                    recentBooks = recentBooks,
                    quickSources = quickSources,
                    hotViewModel = hotViewModel,
                    theme = widgetTheme,
                    layout = widgetLayout,
                    resourceUrl = HomepageWidgetResourceRegistry::toProxyUrl,
                )
            },
            onBack = ::finish,
        )
    }

    companion object {
        const val EXTRA_WIDGET_ID = "widget_id"
        const val DEFAULT_WIDGET_ID = "shelf"

        fun start(context: Context, widgetId: String = DEFAULT_WIDGET_ID) {
            context.startActivity(
                Intent(context, HomepageWidgetEditorActivity::class.java)
                    .putExtra(EXTRA_WIDGET_ID, widgetId)
            )
        }
    }
}
