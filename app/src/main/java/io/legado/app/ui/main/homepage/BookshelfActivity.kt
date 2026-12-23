package io.legado.app.ui.main.homepage

import android.os.Bundle
import androidx.fragment.app.commit
import io.legado.app.base.BaseActivity
import io.legado.app.databinding.ActivityBookshelfPageBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.main.bookshelf.style1.BookshelfFragment1
import io.legado.app.ui.main.bookshelf.style2.BookshelfFragment2
import io.legado.app.utils.viewbindingdelegate.viewBinding

class BookshelfActivity : BaseActivity<ActivityBookshelfPageBinding>() {

    override val binding by viewBinding(ActivityBookshelfPageBinding::inflate)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            val bookshelf = if (AppConfig.bookGroupStyle == 1) BookshelfFragment2(0) else BookshelfFragment1(0)
            supportFragmentManager.commit {
                replace(binding.bookshelfContainer.id, bookshelf)
            }
        }
    }
}
