package io.legado.app.ui.main.homepage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import io.legado.app.ui.association.SourceConfirmImportDialog
import io.legado.app.ui.association.confirmPyImports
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
    private var localImportNotice by mutableStateOf<ImportedSourceNotice?>(null)

    private val importDoc = registerForActivityResult(HandleFileContract()) { result ->
        val uris = (result.uris + listOfNotNull(result.uri)).distinct()
        if (uris.isEmpty()) return@registerForActivityResult
        lifecycleScope.launch {
            val prepared = LocalSourceImport.prepareUris(requireContext(), uris)
            if (prepared.contents.isNotEmpty()) {
                showDialogFragment(
                    SourceConfirmImportDialog(
                        contents = prepared.contents,
                        onImported = { type, key, name, count ->
                            localImportNotice = ImportedSourceNotice(type, key, name, count)
                            Toast.makeText(
                                requireContext(),
                                "已导入「$name」（$count 项）",
                                Toast.LENGTH_LONG,
                            ).show()
                            discoverViewModel.refresh()
                            pyViewModel.refreshSources()
                        },
                        onClosed = {
                            if (prepared.pendingPyUris.isNotEmpty()) {
                                confirmPyImports(prepared.pendingPyUris) {
                                    discoverViewModel.refresh()
                                    pyViewModel.refreshSources()
                                }
                            }
                        },
                    )
                )
            } else if (prepared.pendingPyUris.isNotEmpty()) {
                confirmPyImports(prepared.pendingPyUris) {
                    discoverViewModel.refresh()
                    pyViewModel.refreshSources()
                }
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
                            when (type) {
                                "rss" -> RssSourceLauncher.openByUrl(
                                    requireContext(),
                                    viewLifecycleOwner.lifecycleScope,
                                    key.removePrefix("RSS:"),
                                    fromDiscover = false,
                                )

                                "book" -> {
                                    (activity as? MainActivity)?.switchToDiscoverTab()
                                    discoverViewModel.selectSource(key)
                                }

                                "py" -> {
                                    (activity as? MainActivity)?.switchToDiscoverTab()
                                    pyViewModel.selectSource(key)
                                    discoverViewModel.sources.value
                                        .firstOrNull { it.type == DiscoverSourceType.HOME && it.id == key }
                                        ?.let { discoverViewModel.selectSource(it.key) }
                                }
                            }
                        },
                        onLocalImportRequested = {
                            importDoc.launch {
                                mode = HandleFileContract.FILE
                                allowExtensions = LocalSourceImport.allowExtensions
                                multiple = true
                            }
                        },
                        localImportNotice = localImportNotice,
                        onLocalImportNoticeConsumed = { localImportNotice = null },
                    )
                }
            }
        }
    }
}
