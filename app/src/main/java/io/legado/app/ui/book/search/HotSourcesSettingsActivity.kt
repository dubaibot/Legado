package io.legado.app.ui.book.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.core.view.WindowCompat
import io.legado.app.base.BaseComposeActivity
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.utils.ColorUtils

/**
 * 选择推荐分类独立页入口：持有 [SearchHotViewModel]，供首页「添加推荐分类」与搜索页「选择推荐分类」跳转。
 */
class HotSourcesSettingsActivity : BaseComposeActivity() {
    private val hotViewModel: SearchHotViewModel by viewModels()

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
        HotSourcesSettingsScreen(
            viewModel = hotViewModel,
            onBack = ::finish,
        )
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, HotSourcesSettingsActivity::class.java))
        }
    }
}
