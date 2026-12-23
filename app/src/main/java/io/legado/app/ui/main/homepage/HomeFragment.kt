package io.legado.app.ui.main.homepage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import io.legado.app.ui.book.explore.ExploreShowActivity
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.main.discovery.DiscoverSourceType
import io.legado.app.ui.main.discovery.DiscoverViewModel
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.utils.startActivity

class HomeFragment() : Fragment(), MainFragmentInterface {

    private val viewModel: HomepageViewModel by activityViewModels()
    private val discoverViewModel: DiscoverViewModel by activityViewModels()
    private val pyViewModel: PyHomepageViewModel by activityViewModels()
    private var bottomPaddingPx by mutableIntStateOf(0)

    constructor(position: Int) : this() {
        arguments = Bundle().apply { putInt("position", position) }
    }

    override val position: Int? get() = arguments?.getInt("position")

    override fun updateMainBottomPadding(bottomPadding: Int) {
        bottomPaddingPx = bottomPadding
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        bottomPaddingPx = (activity as? MainActivity)?.mainContentBottomPadding() ?: 0
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                LegadoTheme {
                    HomepageScreen(
                        viewModel = viewModel,
                        bottomPaddingPx = bottomPaddingPx,
                        onBookClick = { name, author, bookUrl, _, _ ->
                            context.startActivity<BookInfoActivity> {
                                putExtra("name", name)
                                putExtra("author", author)
                                putExtra("bookUrl", bookUrl)
                            }
                        },
                        onModuleHeaderClick = { title, sourceUrl, exploreUrl ->
                            if (!exploreUrl.isNullOrBlank()) {
                                context.startActivity<ExploreShowActivity> {
                                    putExtra("exploreName", title)
                                    putExtra("sourceUrl", sourceUrl)
                                    putExtra("exploreUrl", exploreUrl)
                                }
                            }
                        },
                        onOpenQuickSource = { type, key ->
                            (activity as? MainActivity)?.switchToDiscoverTab()
                            when (type) {
                                "book", "rss" -> discoverViewModel.selectSource(key)

                                "py" -> {
                                    pyViewModel.selectSource(key)
                                    discoverViewModel.sources.value
                                        .firstOrNull { it.type == DiscoverSourceType.HOME && it.id == key }
                                        ?.let { discoverViewModel.selectSource(it.key) }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
