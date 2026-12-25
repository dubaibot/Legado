package io.legado.app.ui.book.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import io.legado.app.base.BaseComposeActivity

/**
 * 推荐设置独立页入口：持有 [SearchHotViewModel]，供首页「添加推荐分类」与搜索页「推荐设置」跳转。
 */
class HotSourcesSettingsActivity : BaseComposeActivity() {
    private val hotViewModel: SearchHotViewModel by viewModels()

    override fun onActivityCreated(savedInstanceState: Bundle?) = Unit

    @Composable
    override fun ComposeContent() {
        HotSourcesSettingsScreen(
            viewModel = hotViewModel,
            onBack = ::finish,
            onSaved = ::finish,
        )
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, HotSourcesSettingsActivity::class.java))
        }
    }
}
