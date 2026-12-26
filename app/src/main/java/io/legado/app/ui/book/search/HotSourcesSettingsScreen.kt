package io.legado.app.ui.book.search

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import io.legado.app.R
import io.legado.app.constant.AppPattern
import io.legado.app.lib.theme.view.ThemeCheckBox
import io.legado.app.ui.main.discovery.explore.DiscoverExploreKindsController
import io.legado.app.ui.main.discovery.explore.ExploreSettingsDialog
import io.legado.app.ui.main.homepage.HomeSourceManagementStore
import io.legado.app.ui.widget.components.AppPageTopBar
import io.legado.app.ui.widget.components.FlexWrapItemSpec
import io.legado.app.ui.widget.components.dialog.AppTagGridDialog
import io.legado.app.utils.splitNotBlank
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * 选择推荐分类独立页：勾选各源的热门分类，弹窗「确定」即自动保存，系统返回不保存未确认的弹窗草稿。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HotSourcesSettingsScreen(
    viewModel: SearchHotViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(viewModel.selections) }
    var dialogDraft by remember { mutableStateOf<List<HotSelection>>(emptyList()) }
    var selectedOrder by remember {
        mutableStateOf(viewModel.selections.map { it.sourceUrl }.distinct())
    }

    fun commitDraft(next: List<HotSelection>) {
        val active = next.map { it.sourceUrl }.distinct().toSet()
        selectedOrder = selectedOrder.filter { it in active } + (active - selectedOrder.toSet())
        val order = selectedOrder
        val orderedNext = next.sortedBy { selection ->
            order.indexOf(selection.sourceUrl).takeIf { it >= 0 } ?: Int.MAX_VALUE
        }
        draft = orderedNext
        val mergedSourceOrder = (selectedOrder + viewModel.sourceOrder).distinct()
        viewModel.saveConfiguration(orderedNext, mergedSourceOrder, viewModel.addressOrders)
    }

    LaunchedEffect(viewModel.selections) {
        draft = viewModel.selections
        selectedOrder = viewModel.selections.map { it.sourceUrl }.distinct()
    }
    var selectedKind by rememberSaveable { mutableStateOf("ALL") }
    val selectedGroups = remember { mutableStateMapOf<String, String>() }
    var sourceQuery by rememberSaveable { mutableStateOf("") }
    var categoryDialogKey by remember { mutableStateOf<String?>(null) }
    var filterSourceUrl by rememberSaveable { mutableStateOf("") }
    var showExploreSettings by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refreshExtraSources() }
    val pyAssignments = remember(viewModel.videoSources) {
        HomeSourceManagementStore.groups("PY").assignments
    }
    val defaultFilterSource = remember(viewModel.sources, viewModel.selections) {
        viewModel.selections.firstOrNull { selection ->
            viewModel.sources.any { it.bookSourceUrl == selection.sourceUrl }
        }?.sourceUrl ?: viewModel.sources.firstOrNull()?.bookSourceUrl.orEmpty()
    }
    LaunchedEffect(defaultFilterSource, viewModel.sources) {
        if (filterSourceUrl.isBlank() ||
            viewModel.sources.none { it.bookSourceUrl == filterSourceUrl }
        ) {
            filterSourceUrl = defaultFilterSource
        }
    }
    LaunchedEffect(filterSourceUrl) {
        if (filterSourceUrl.isNotBlank()) viewModel.loadDiscoverKinds(filterSourceUrl)
    }
    val kindsController = remember(filterSourceUrl) {
        DiscoverExploreKindsController(context as? AppCompatActivity, scope) { url ->
            viewModel.loadDiscoverKinds(url, force = true)
        }
    }
    DisposableEffect(kindsController) {
        onDispose { kindsController.saveInfoMaps() }
    }
    val settingKinds = viewModel.discoverSettingKinds[filterSourceUrl].orEmpty()
    val allOptions = remember(
        viewModel.sources,
        viewModel.rssSources,
        viewModel.videoSources,
        pyAssignments,
    ) {
        buildList {
            viewModel.sources.forEach {
                add(
                    HotSourceOption(
                        "BOOK",
                        it.bookSourceUrl,
                        it.bookSourceName,
                        groupsOf(it.bookSourceGroup),
                    )
                )
            }
            viewModel.rssSources.forEach {
                add(
                    HotSourceOption(
                        "RSS",
                        "rss:${it.sourceUrl}",
                        it.sourceName,
                        groupsOf(it.sourceGroup),
                    )
                )
            }
            viewModel.videoSources.filter { it.id != "test_video" }.forEach { info ->
                add(
                    HotSourceOption(
                        "PY",
                        "py:${info.id}",
                        info.name,
                        groupsOf(pyAssignments["PY:${info.id}"]),
                    )
                )
            }
        }
    }
    val kindOptions = allOptions.filter { selectedKind == "ALL" || it.kind == selectedKind }
    val groups = buildList {
        add("全部")
        add("未分组")
        kindOptions.forEach { option ->
            option.groups.forEach { if (it !in this) add(it) }
        }
    }
    val selectedGroup = selectedGroups[selectedKind]?.takeIf { it in groups } ?: "全部"
    val query = sourceQuery.trim()
    val matchingOptions = kindOptions.filter { option ->
        (selectedGroup == "全部" || selectedGroup in option.groups) &&
            (query.isEmpty() || option.name.contains(query, true) ||
                option.key.contains(query, true))
    }
    val displayOptions = remember(matchingOptions, selectedOrder) {
        matchingOptions.sortedBy { option ->
            val idx = selectedOrder.indexOf(option.key)
            if (idx >= 0) idx else Int.MAX_VALUE
        }
    }
    val listState = rememberLazyListState()
    var hasDragged by remember { mutableStateOf(false) }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromKey = from.key as? String ?: return@rememberReorderableLazyListState
        val toKey = to.key as? String ?: return@rememberReorderableLazyListState
        if (fromKey !in selectedOrder || toKey !in selectedOrder) {
            return@rememberReorderableLazyListState
        }
        selectedOrder = selectedOrder.toMutableList().apply {
            val fromIndex = indexOf(fromKey)
            val toIndex = indexOf(toKey)
            if (fromIndex >= 0 && toIndex >= 0) {
                add(toIndex, removeAt(fromIndex))
            }
        }
        hasDragged = true
    }
    LaunchedEffect(reorderState.isAnyItemDragging) {
        if (hasDragged && !reorderState.isAnyItemDragging && selectedOrder.isNotEmpty()) {
            commitDraft(draft)
        }
    }
    val allLabel = stringResource(R.string.all)
    val dialogOption = categoryDialogKey?.let { key -> allOptions.firstOrNull { it.key == key } }
    val dialogCandidates = remember(
        dialogOption,
        viewModel.discoverKinds,
        viewModel.rssKinds,
        viewModel.videoKinds,
        allLabel,
    ) {
        if (dialogOption == null) {
            emptyList()
        } else {
            when (dialogOption.kind) {
                "BOOK" -> viewModel.discoverKinds[dialogOption.key].orEmpty().map { item ->
                    val label = if (item.text == allLabel && !item.group.isNullOrBlank()) {
                        "${item.group} · ${item.text}"
                    } else {
                        item.text
                    }
                    HotKindCandidate(
                        title = item.text,
                        url = item.url.orEmpty(),
                        label = label,
                        itemSpec = FlexWrapItemSpec(style = item.kind.style()),
                    )
                }

                "RSS" -> viewModel.rssKinds[dialogOption.key.removePrefix("rss:")]
                    .orEmpty()
                    .map { (title, url) ->
                        val label = title.ifBlank { dialogOption.name }
                        HotKindCandidate(label, url, label, null)
                    }

                "PY" -> viewModel.videoKinds[dialogOption.key].orEmpty().map { (id, name) ->
                    val label = name.ifBlank { id }
                    HotKindCandidate(label, id, label, null)
                }

                else -> emptyList()
            }.distinctBy { it.url }
        }
    }
    val dialogLoading = dialogOption?.key?.let { it in viewModel.loadingKinds } == true
    val dialogLoaded = dialogOption?.let { option ->
        when (option.kind) {
            "BOOK" -> viewModel.discoverKinds.containsKey(option.key)
            "RSS" -> viewModel.rssKinds.containsKey(option.key.removePrefix("rss:"))
            "PY" -> viewModel.videoKinds.containsKey(option.key)
            else -> false
        }
    } == true
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        AppPageTopBar(
            title = "选择推荐分类",
            onBackClick = onBack,
            showBackground = false,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            actions = {
                if (settingKinds.isNotEmpty()) {
                    IconButton(onClick = { showExploreSettings = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_topbar_tune),
                            contentDescription = "筛选设置",
                        )
                    }
                }
            },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已选 ${draft.size} 项",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { commitDraft(emptyList()) }) { Text("清除选择") }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(35.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.0625f))
                    .border(
                        BorderStroke(
                            0.5.dp,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.0625f),
                        ),
                        RoundedCornerShape(35.dp),
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sourceQuery.isEmpty()) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search_hint),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(8.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                BasicTextField(
                    value = sourceQuery,
                    onValueChange = { sourceQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        Box {
                            if (sourceQuery.isEmpty()) {
                                Text(
                                    text = "搜索",
                                    style = TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                        fontSize = 14.sp,
                                    ),
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                if (sourceQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { sourceQuery = "" },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "清空搜索",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("ALL" to "全部", "BOOK" to "书源", "RSS" to "订阅源", "PY" to "py源")
                    .forEach { (kind, label) ->
                        SearchPill(selectedKind == kind, label) { selectedKind = kind }
                    }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { group ->
                    SearchPill(selectedGroup == group, group) {
                        selectedGroups[selectedKind] = group
                    }
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (displayOptions.isEmpty()) item {
                Text(
                    if (kindOptions.isEmpty()) "暂无可用源" else "没有匹配的源",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            items(displayOptions, key = { it.key }) { option ->
                val selected = draft.filter { it.sourceUrl == option.key }
                val canDrag = option.key in selectedOrder
                ReorderableItem(reorderState, key = option.key) { isDragging ->
                    HotSourceCard(
                        option = option,
                        selected = selected,
                        onSelectFilterTarget = {
                            if (option.kind == "BOOK" && filterSourceUrl != option.key) {
                                filterSourceUrl = option.key
                                viewModel.loadDiscoverKinds(option.key)
                            }
                        },
                        onPickCategories = {
                            dialogDraft = draft
                            categoryDialogKey = option.key
                            loadCategory(viewModel, option)
                        },
                        onToggleSourceChecked = { checked ->
                            if (checked) {
                                dialogDraft = draft
                                categoryDialogKey = option.key
                                loadCategory(viewModel, option)
                            } else {
                                commitDraft(draft.filterNot { it.sourceUrl == option.key })
                            }
                        },
                        onRemoveSelection = { selection ->
                            commitDraft(draft.filterNot {
                                it.sourceUrl == selection.sourceUrl && it.url == selection.url
                            })
                        },
                        dragModifier = Modifier
                            .zIndex(if (isDragging) 1f else 0f)
                            .then(
                                if (canDrag) Modifier.longPressDraggableHandle()
                                else Modifier
                            ),
                    )
                }
            }
        }
    }
    if (dialogOption != null) {
        when {
            dialogCandidates.isNotEmpty() -> {
                val sourceKey = dialogOption.key
                val selectedUrls = dialogDraft
                    .filter { it.sourceUrl == sourceKey }
                    .map { it.url }
                    .toSet()
                AppTagGridDialog(
                    title = "选择分类 · ${dialogOption.name}",
                    options = dialogCandidates.map { it.label },
                    selectedIndex = -1,
                    onSelect = {},
                    onDismissRequest = { categoryDialogKey = null },
                    itemSpecs = dialogCandidates
                        .takeIf { candidates -> candidates.all { it.itemSpec != null } }
                        ?.map { it.itemSpec!! },
                    selectedIndices = dialogCandidates.mapIndexedNotNull { index, candidate ->
                        index.takeIf { candidate.url in selectedUrls }
                    }.toSet(),
                    onToggle = { index ->
                        dialogCandidates.getOrNull(index)?.let { candidate ->
                            val exists = dialogDraft.any {
                                it.sourceUrl == sourceKey && it.url == candidate.url
                            }
                            dialogDraft = if (exists) {
                                dialogDraft.filterNot {
                                    it.sourceUrl == sourceKey && it.url == candidate.url
                                }
                            } else {
                                dialogDraft + HotSelection(sourceKey, candidate.title, candidate.url)
                            }
                        }
                    },
                    confirmText = "确定",
                    onConfirm = {
                        commitDraft(dialogDraft)
                        categoryDialogKey = null
                    },
                )
            }

            dialogLoading -> AlertDialog(
                onDismissRequest = { categoryDialogKey = null },
                title = { Text("选择分类 · ${dialogOption.name}") },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("正在加载分类…")
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { categoryDialogKey = null }) { Text("取消") }
                },
            )

            !dialogLoaded -> AlertDialog(
                onDismissRequest = { categoryDialogKey = null },
                title = { Text("选择分类 · ${dialogOption.name}") },
                text = { Text("加载失败") },
                confirmButton = {
                    TextButton(onClick = {
                        when (dialogOption.kind) {
                            "BOOK" -> viewModel.loadDiscoverKinds(dialogOption.key, force = true)
                            else -> loadCategory(viewModel, dialogOption)
                        }
                    }) { Text("重试") }
                },
                dismissButton = {
                    TextButton(onClick = { categoryDialogKey = null }) { Text("取消") }
                },
            )

            else -> AlertDialog(
                onDismissRequest = { categoryDialogKey = null },
                title = { Text("选择分类 · ${dialogOption.name}") },
                text = { Text("该源暂无可用分类") },
                confirmButton = {
                    TextButton(onClick = { categoryDialogKey = null }) { Text("确定") }
                },
            )
        }
    }
    if (showExploreSettings && settingKinds.isNotEmpty()) {
        ExploreSettingsDialog(
            sourceUrl = filterSourceUrl,
            items = settingKinds,
            controller = kindsController,
            onRefresh = { viewModel.loadDiscoverKinds(filterSourceUrl, force = true) },
            onDismiss = { showExploreSettings = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HotSourceCard(
    option: HotSourceOption,
    selected: List<HotSelection>,
    onSelectFilterTarget: () -> Unit,
    onPickCategories: () -> Unit,
    onToggleSourceChecked: (Boolean) -> Unit,
    onRemoveSelection: (HotSelection) -> Unit,
    dragModifier: Modifier = Modifier,
) {
    val clickableModifier = if (option.kind == "BOOK") {
        Modifier.clickable(onClick = onSelectFilterTarget)
    } else {
        Modifier
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().then(clickableModifier).then(dragModifier),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AndroidView(
                    modifier = Modifier.padding(end = 4.dp),
                    factory = { viewContext ->
                        ThemeCheckBox(viewContext, null).apply {
                            setOnUserCheckedChangeListener { isChecked ->
                                onToggleSourceChecked(isChecked)
                            }
                        }
                    },
                    update = { it.isChecked = selected.isNotEmpty() },
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        option.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val typeLabel = when (option.kind) {
                        "BOOK" -> "书源"
                        "RSS" -> "订阅源"
                        "PY" -> "py源"
                        else -> option.kind
                    }
                    Text(
                        if (selected.isEmpty()) typeLabel else "$typeLabel · 已选 ${selected.size} 项",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onPickCategories) { Text("选择分类") }
            }
            if (selected.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    selected.forEach { selection ->
                        Surface(
                            onClick = { onRemoveSelection(selection) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(
                                Modifier.padding(
                                    start = 10.dp,
                                    end = 6.dp,
                                    top = 4.dp,
                                    bottom = 4.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    selection.title.ifBlank { "默认" },
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "移除",
                                    modifier = Modifier.padding(start = 2.dp).size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun groupsOf(raw: String?): List<String> =
    raw?.splitNotBlank(AppPattern.splitGroupRegex)?.toList().orEmpty()
        .ifEmpty { listOf("未分组") }

private fun loadCategory(viewModel: SearchHotViewModel, option: HotSourceOption) {
    when (option.kind) {
        "BOOK" -> viewModel.loadDiscoverKinds(option.key)
        "RSS" -> viewModel.loadRssKinds(option.key.removePrefix("rss:"))
        "PY" -> viewModel.loadVideoKinds("py", option.key.removePrefix("py:"))
    }
}

private data class HotKindCandidate(
    val title: String,
    val url: String,
    val label: String,
    val itemSpec: FlexWrapItemSpec?,
)
