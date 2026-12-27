package io.legado.app.ui.main.homepage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import io.legado.app.ui.association.SourceConfirmImportDialog
import io.legado.app.ui.association.SourceOpenDispatcher
import io.legado.app.ui.book.explore.ExploreShowActivity
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.file.LocalSourceImport
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.main.discovery.DiscoverSourceType
import io.legado.app.ui.main.discovery.DiscoverViewModel
import io.legado.app.ui.main.rss.RssSourceLauncher
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.launch

class HomeFragment() : Fragment(), MainFragmentInterface {

    private val viewModel: HomepageViewModel by activityViewModels()
    private val discoverViewModel: DiscoverViewModel by activityViewModels()
    private val pyViewModel: PyHomepageViewModel by activityViewModels()
    private var bottomPaddingPx by mutableIntStateOf(0)

    private val importDoc = registerForActivityResult(HandleFileContract()) { result ->
        val uris = (result.uris + listOfNotNull(result.uri)).distinct()
        if (uris.isEmpty()) return@registerForActivityResult
        lifecycleScope.launch {
            val prepared = LocalSourceImport.prepareUris(requireContext(), uris)
            if (prepared.totalCount > 0) {
                showDialogFragment(
                    SourceConfirmImportDialog(
                        contents = prepared.contents,
                        pyDrafts = prepared.pyDrafts,
                        useHostPrompt = true,
                        onImported = { _, _, _, _ ->
                            discoverViewModel.refresh()
                            pyViewModel.refreshSources()
                        },
                    )
                )
            } else {
                Toast.makeText(
                    requireContext(),
                    if (prepared.failedCount > 0) {
                        "导入失败：${prepared.failedCount} 个文件无法识别"
                    } else {
                        "未选择有效文件"
                    },
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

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
                            SourceOpenDispatcher.open(requireContext(), type, key)
                        },
                        onLocalImportRequested = {
                            importDoc.launch {
                                mode = HandleFileContract.FILE
                                allowExtensions = LocalSourceImport.allowExtensions
                                multiple = true
                            }
                        },
                    )
                }
            }
        }
    }
}
